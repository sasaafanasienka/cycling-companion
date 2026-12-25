package com.velocompanion.companion.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest

/**
 * Наблюдение за сетью руля через платформенные колбэки (E06-REQ-02, ADR-012).
 *
 * Регистрируется один раз на `NetworkRequest` с возможностью интернета, а не
 * только `registerDefaultNetworkCallback`: системе по умолчанию может быть
 * Wi-Fi, и тогда Bluetooth-тетеринг как «не дефолтная» сеть вовсе не попал бы
 * в колбэк, а E06 обязан предпочитать его (E06-REQ-09). Колбэк видит все
 * интернет-сети, включая невалидированные, — по ним выставляется NoUpstream.
 *
 * Никакого опроса и таймера: после регистрации и одного стартового отчёта о
 * текущих сетях состояние меняют только `onAvailable` / `onCapabilitiesChanged`
 * / `onLost`. Приложение только читает возможности сети; тетеринг, радио и
 * настройки ему не принадлежат (E06-REQ-22..25).
 */
class AndroidNetworkMonitor(
    context: Context,
    private val probe: NetworkProbe,
) {

    private val appContext: Context = context.applicationContext
    private val connectivity: ConnectivityManager? =
        appContext.getSystemService(ConnectivityManager::class.java)
    private var registered: Boolean = false

    private val callback: ConnectivityManager.NetworkCallback = object : ConnectivityManager.NetworkCallback() {

        override fun onAvailable(network: Network) {
            probe.onNetworkAvailable(network.networkHandle, factsOf(network))
        }

        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            probe.onCapabilitiesChanged(network.networkHandle, capabilities.toFacts())
        }

        override fun onLost(network: Network) {
            probe.onNetworkLost(network.networkHandle)
        }
    }

    /** Начать наблюдение; повторный вызов безопасен. */
    fun start() {
        if (registered) return
        val manager = connectivity
        if (manager == null) {
            probe.onObservationUnavailable("менеджер сети недоступен")
            return
        }
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        try {
            manager.registerNetworkCallback(request, callback)
            registered = true
        } catch (refused: SecurityException) {
            probe.onObservationUnavailable("система не дала наблюдать за сетью")
            return
        } catch (refused: RuntimeException) {
            // A platform that already exhausted its callback slots, or a ROM
            // that rejects the request, must not take the ride screen down.
            probe.onObservationUnavailable("система не дала наблюдать за сетью")
            return
        }

        // The callback above reports every network that already matches the
        // request, so a connected phone needs no extra read. The one case the
        // request cannot report is "no network at all": there is nothing to
        // call back about. Reading the active network once turns Unknown into
        // Off for that case (E06-REQ-01, 05); no timer is involved. A refusal
        // here is the same explicit unavailable observation, not a crash.
        val active = try {
            manager.activeNetwork
        } catch (refused: SecurityException) {
            probe.onObservationUnavailable("система не дала наблюдать за сетью")
            return
        } catch (refused: RuntimeException) {
            probe.onObservationUnavailable("система не дала наблюдать за сетью")
            return
        }
        if (active == null) {
            probe.onNetworkReport(emptyMap())
        }
    }

    /** Прекратить наблюдение; повторный вызов безопасен. */
    fun stop() {
        if (!registered) return
        registered = false
        try {
            connectivity?.unregisterNetworkCallback(callback)
        } catch (notRegistered: IllegalArgumentException) {
            // The platform already dropped the callback: nothing to release.
        }
    }

    private fun factsOf(network: Network): NetworkFacts =
        connectivity?.getNetworkCapabilities(network)?.toFacts() ?: NetworkFacts()

    private fun NetworkCapabilities.toFacts(): NetworkFacts = NetworkFacts(
        bluetooth = hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH),
        wifi = hasTransport(NetworkCapabilities.TRANSPORT_WIFI),
        internet = hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
        validated = hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
    )
}
