package com.velocompanion.companion.network

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Чистая машина состояния сети руля (E06-REQ-01..17, ADR-012).
 *
 * Обновляется только входящими сообщениями платформы: полным отчётом при
 * регистрации наблюдения и колбэками `onNetworkAvailable` /
 * `onCapabilitiesChanged` / `onNetworkLost`. Никакого таймера и опроса здесь
 * нет: между сообщениями состояние не меняется, поэтому тайлы недоступны в
 * тот же момент, когда пришла потеря сети, а не через таймаут (E06-REQ-02,
 * 17, A-7).
 *
 * Сеть хранится по непрозрачному ключу платформы (handle): приложению не
 * нужны её имя, адрес или иные факты. Предпочтение транспорта вычисляется при
 * каждом сообщении заново — «залипшего» Bluetooth нет (E06-REQ-10).
 */
class NetworkProbe {

    private val lock = Any()
    private val networks = LinkedHashMap<Long, NetworkFacts>()
    private var reported: Boolean = false
    private var state: NetworkState = NetworkState.UNKNOWN
    private var transport: NetworkTransport = NetworkTransport.NONE
    private var observation: NetworkObservation = NetworkObservation.Available
    private var listener: ((NetworkSnapshot) -> Unit)? = null

    private val _snapshot = MutableStateFlow(NetworkSnapshot())

    /** Текущее состояние для экрана, диагностики и карты E03 (ADR-014). */
    val snapshot: StateFlow<NetworkSnapshot> = _snapshot.asStateFlow()

    /**
     * Подписка на переходы состояния/предпочитаемого транспорта (E06-REQ-26).
     *
     * Слушатель вызывается ровно один раз на каждый переход, синхронно и вне
     * блокировки: так журнал не зависит от скорости коллектора `StateFlow` и не
     * теряет быстрые пары переходов. Смена только доступности наблюдения
     * слушателя не зовёт — строка журнала несёт лишь состояние и транспорт.
     */
    fun setListener(listener: ((NetworkSnapshot) -> Unit)?) {
        synchronized(lock) { this.listener = listener }
    }

    /**
     * Полный отчёт платформы при старте наблюдения.
     *
     * Пустой отчёт — это тоже отчёт: до него состояние [NetworkState.UNKNOWN],
     * после него — [NetworkState.OFF] (E06-REQ-01, 05). Если до этого сеть была
     * Up, потеря даёт [NetworkState.DROPPED] (E06-REQ-07).
     */
    fun onNetworkReport(networks: Map<Long, NetworkFacts>) {
        val next = synchronized(lock) {
            this.networks.clear()
            this.networks.putAll(networks)
            reported = true
            recomputeLocked()
        }
        deliver(next)
    }

    /** Колбэк платформы: сеть появилась. */
    fun onNetworkAvailable(handle: Long, facts: NetworkFacts) {
        val next = synchronized(lock) {
            networks[handle] = facts
            reported = true
            recomputeLocked()
        }
        deliver(next)
    }

    /** Колбэк платформы: у сети изменились возможности. */
    fun onCapabilitiesChanged(handle: Long, facts: NetworkFacts) {
        onNetworkAvailable(handle, facts)
    }

    /** Колбэк платформы: сеть пропала. */
    fun onNetworkLost(handle: Long) {
        val next = synchronized(lock) {
            networks.remove(handle)
            reported = true
            recomputeLocked()
        }
        deliver(next)
    }

    /**
     * Платформа отказала в наблюдении (E06-REQ-21, INV-5).
     *
     * Состояние сети не выдумывается: остаётся прежним (обычно Unknown), но
     * наблюдение становится явно недоступным, а тайлы — недоступными.
     */
    fun onObservationUnavailable(reason: String) {
        synchronized(lock) {
            observation = NetworkObservation.Unavailable(reason)
            publishLocked()
        }
    }

    /** Наблюдение снова доступно (например, после перезапуска Activity). */
    fun onObservationAvailable() {
        synchronized(lock) {
            observation = NetworkObservation.Available
            publishLocked()
        }
    }

    private data class Transition(val snapshot: NetworkSnapshot, val changed: Boolean)

    /**
     * Пересчитать состояние и предпочитаемый транспорт.
     *
     * Валидированные Bluetooth/Wi-Fi сети с интернетом дают Up; Bluetooth
     * предпочитается Wi-Fi, а без валидированной Bluetooth-сети Wi-Fi
     * принимается как резерв (E06-REQ-09..11). Internet-сеть без валидации —
     * NoUpstream (E06-REQ-06). Потеря сети после Up — Dropped; потеря после Off
     * или Unknown — Off (E06-REQ-05, 07). Возврат валидированной сети из любого
     * состояния — Up (E06-REQ-08).
     */
    private fun recomputeLocked(): Transition {
        if (!reported) {
            state = NetworkState.UNKNOWN
            transport = NetworkTransport.NONE
        } else {
            val internet = networks.values.filter { it.internetPath }
            val usable = networks.values.filter { it.usablePath }
            val bluetooth = usable.any { it.bluetooth }
            val wifi = usable.any { it.wifi }
            val nextState = when {
                bluetooth || wifi -> NetworkState.UP
                internet.isNotEmpty() -> NetworkState.NO_UPSTREAM
                state == NetworkState.UP || state == NetworkState.DROPPED -> NetworkState.DROPPED
                else -> NetworkState.OFF
            }
            state = nextState
            transport = when {
                nextState != NetworkState.UP -> NetworkTransport.NONE
                bluetooth -> NetworkTransport.BLUETOOTH
                else -> NetworkTransport.WIFI
            }
        }
        return publishLocked()
    }

    /** Обновить StateFlow и сообщить, изменились ли состояние или транспорт. */
    private fun publishLocked(): Transition {
        val previous = _snapshot.value
        val next = NetworkSnapshot(state = state, transport = transport, observation = observation)
        _snapshot.value = next
        return Transition(
            snapshot = next,
            changed = next.state != previous.state || next.transport != previous.transport,
        )
    }

    private fun deliver(transition: Transition) {
        // The listener is read under the lock but invoked outside it: a journal
        // write must never block a network callback holding this probe's lock.
        if (transition.changed) {
            val current = synchronized(lock) { listener }
            current?.invoke(transition.snapshot)
        }
    }
}
