package com.velocompanion.companion.map

import com.velocompanion.companion.network.NetworkSnapshot
import com.velocompanion.companion.network.NetworkState
import com.velocompanion.companion.network.TileAccess

/**
 * Причина, по которой карта доступна или явно недоступна (E03-REQ-34,
 * ADR-013).
 *
 * Ровно пять значений и ни одного «загружается»: недоступность показывается
 * сразу, без таймаута и спиннера (E03-REQ-29, 46). Состояние выводится из
 * фактов [MapAvailabilityRule], а не хранится отдельным флагом, поэтому не
 * может разойтись с сетью E06, ключом и квотой.
 */
enum class MapAvailability {
    Ready,
    NoNetwork,
    NoKey,
    QuotaExceeded,
    NoTile,
}

/**
 * Факты одного вывода доступности карты.
 *
 * [network] — снимок E06; карта читает его `NetworkState` и вердикт
 * `TileAccess`, но не пересчитывает сеть сама (E03-REQ-28). [source] — шов
 * стиля; [rendererReady] = false означает, что рендерер не смог стартовать
 * (E03-REQ-47). [quotaExceeded] защёлкивается на HTTP 429 провайдера и
 * останавливает повторы (E03-REQ-35). [tileAvailable] = false — нет доступного
 * тайла и нет кэшированного кадра (E03-REQ-36).
 */
data class MapAvailabilityFacts(
    val network: NetworkSnapshot = NetworkSnapshot(),
    val source: MapStyleSource,
    val rendererReady: Boolean = true,
    val quotaExceeded: Boolean = false,
    val tileAvailable: Boolean = true,
)

/**
 * Чистое правило `MapAvailability` (E03-REQ-28..37).
 *
 * Порядок причин: ключ конфигурации важнее сети (prod-сборка без URL всегда
 * `NoKey`), квота провайдера защёлкивается до возврата сети, затем сеть E06,
 * затем отсутствие кадра/рендерера. Все недоступные значения дают одну и ту же
 * явную заглушку «Нет карты» и оставляют экран поездки достижимым (INV-5).
 */
object MapAvailabilityRule {

    fun evaluate(facts: MapAvailabilityFacts): MapAvailability = when {
        facts.source.styleUrl.isNullOrBlank() && facts.source.requiresKey -> MapAvailability.NoKey
        facts.quotaExceeded -> MapAvailability.QuotaExceeded
        facts.network.state != NetworkState.UP ||
            facts.network.tileAccess != TileAccess.AVAILABLE -> MapAvailability.NoNetwork
        facts.source.styleUrl.isNullOrBlank() -> MapAvailability.NoTile
        !facts.rendererReady -> MapAvailability.NoTile
        !facts.tileAvailable -> MapAvailability.NoTile
        else -> MapAvailability.Ready
    }

    /** Карта рисуется только в `Ready`; любое другое значение — явное «Нет карты». */
    fun showsMap(facts: MapAvailabilityFacts): Boolean =
        evaluate(facts) == MapAvailability.Ready
}
