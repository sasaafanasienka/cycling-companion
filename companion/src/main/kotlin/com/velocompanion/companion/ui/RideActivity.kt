package com.velocompanion.companion.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.velocompanion.companion.BuildConfig
import com.velocompanion.companion.app.CompanionLinkService
import com.velocompanion.companion.app.RideGraph
import com.velocompanion.companion.map.MapAvailability
import com.velocompanion.companion.map.MapAvailabilityFacts
import com.velocompanion.companion.map.MapAvailabilityRule
import com.velocompanion.companion.map.MapScreen
import com.velocompanion.companion.map.MapStyleConfig
import com.velocompanion.companion.network.NetworkState
import com.velocompanion.companion.network.TileAccess
import com.velocompanion.companion.platform.AndroidBluetoothStatusSource
import com.velocompanion.companion.platform.AndroidPermissionGateway
import com.velocompanion.companion.platform.AndroidPlatformCapabilities
import com.velocompanion.companion.platform.AndroidRideAccessSource
import com.velocompanion.companion.platform.AndroidOwnFixSource
import com.velocompanion.companion.platform.AndroidRideWindow
import com.velocompanion.companion.ride.CompanionRideRuntime
import com.velocompanion.companion.ride.FallbackPowerPort
import com.velocompanion.companion.ride.ResidentKind
import com.velocompanion.companion.ride.RideSettings
import com.velocompanion.companion.ride.RideSettingsRepository
import com.velocompanion.companion.ride.RideSourceOptions
import com.velocompanion.companion.ride.RideSourceProvider
import com.velocompanion.companion.ride.RideWindowPort
import com.velocompanion.companion.ride.RideWindowRule
import com.velocompanion.companion.ride.SharedPreferencesRideSettingsStore
import com.velocompanion.companion.ride.SpeedValue
import com.velocompanion.companion.ride.ui.CallCard
import com.velocompanion.companion.ride.ui.CenterCardStub
import com.velocompanion.companion.ride.ui.MediaCard
import com.velocompanion.companion.ride.ui.MissedCallCard
import com.velocompanion.companion.ride.ui.NotificationCard
import com.velocompanion.companion.ride.ui.RideScreen
import com.velocompanion.companion.ui.theme.LocalVeloColors
import com.velocompanion.companion.ui.theme.VelocompanionTheme

/**
 * Экран поездки — вторая поверхность оболочки, а не замена сопряжению
 * (`CompanionActivity` остаётся как есть).
 *
 * Портрет задан манифестом (E02-REQ-02), edge-to-edge включён (E02-REQ-03),
 * экран держится `FLAG_KEEP_SCREEN_ON` (AD-10), а не wakelock'ом; яркость окна и
 * флаг идут через один оконный порт [RideWindowRule] (E02-REQ-121, 126).
 *
 * Источник кадров берётся из [RideSourceProvider]: живой поток из линка
 * (`E01` s08). Без данных экран показывает прочерк, а не выдуманные числа
 * (INV-13, E02-INV-3). Три настройки райдера — в schema-versioned
 * `SharedPreferences` и переживают перезапуск процесса (E02-REQ-122).
 */
class RideActivity : ComponentActivity() {

    private var graph: RideGraph? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val options = RideSourceOptions(
            demoCard = intent.getBooleanExtra(EXTRA_DEMO_CARD, false),
            demoStrip = intent.getBooleanExtra(EXTRA_DEMO_STRIP, false),
            versionIncompatible = intent.getBooleanExtra(EXTRA_VERSION_INCOMPATIBLE, false),
            noLink = intent.getBooleanExtra(EXTRA_NO_LINK, false),
            highContrast = intent.getBooleanExtra(EXTRA_HIGH_CONTRAST, false),
            demoStream = intent.getBooleanExtra(EXTRA_DEMO_STREAM, false),
            stationary = intent.getBooleanExtra(EXTRA_STATIONARY, false),
            demoStale = intent.getBooleanExtra(EXTRA_DEMO_STALE, false),
            demoEnd = intent.getBooleanExtra(EXTRA_DEMO_END, false),
            demoFilter = intent.getBooleanExtra(EXTRA_DEMO_FILTER, false),
            demoNotification = intent.getStringExtra(EXTRA_DEMO_NOTIFICATION),
            demoMedia = intent.getStringExtra(EXTRA_DEMO_MEDIA),
            demoPosition = intent.getBooleanExtra(EXTRA_DEMO_POSITION, false),
            demoFallback = intent.getBooleanExtra(EXTRA_DEMO_FALLBACK, false),
        )
        val frames = RideSourceProvider.create(options)

        val settingsRepository = RideSettingsRepository(
            SharedPreferencesRideSettingsStore(
                getSharedPreferences(SharedPreferencesRideSettingsStore.PREFS_NAME, MODE_PRIVATE),
            ),
        )
        val settings: RideSettings = settingsRepository.settings.value
        val windowPort: RideWindowPort = AndroidRideWindow(window)
        RideWindowRule.apply(
            port = windowPort,
            layoutVisible = true,
            brightnessPercent = settings.brightnessPercent,
        )

        // Тема всегда тёмная, поэтому и системные иконки всегда светлые: иначе на
        // светлой системной теме иконки статус-бара исчезают на нашем фоне
        // (E02-REQ-03, 09).
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )

        val capabilities = AndroidPlatformCapabilities(applicationContext)
        val accessSource = AndroidRideAccessSource(
            context = applicationContext,
            permissions = AndroidPermissionGateway(applicationContext, capabilities),
            bluetooth = AndroidBluetoothStatusSource(applicationContext),
        )
        // E03 s03: own GNSS only behind the rider's fallback button; the
        // callback drives the one connection service's guarded `location` type.
        val fallbackPower = FallbackPowerPort { active ->
            CompanionRideRuntime.fallbackLocationActive = active
            CompanionLinkService.refresh(applicationContext)
        }
        val ride = RideGraph(
            frames = frames,
            demoCard = options.demoCard,
            demoStrip = options.demoStrip,
            highContrast = options.highContrast,
            settingsRepository = settingsRepository,
            accessSource = accessSource,
            onOpenAppSettings = ::openAppSettings,
            demoHoldZeros = intent.getBooleanExtra(EXTRA_DEMO_ZEROS, false),
            ownFixSource = AndroidOwnFixSource(applicationContext),
            fallbackPower = fallbackPower,
        )
        graph = ride
        ride.start()

        // Каркас карточки с длинным текстом: только для проверки предела
        // налезания на эмуляторе (E02-REQ-74). Содержимое карточки приходит в E04
        // через тот же параметр, поэтому раскладка от этой ветки не зависит.
        val longCard = intent.getBooleanExtra(EXTRA_LONG_CARD, false)

        setContent {
            VelocompanionTheme {
                val state by ride.state.collectAsState()
                // E03 reads E06's network snapshot: NetworkState and the TileAccess
                // verdict are consumed, never recomputed here (E03-REQ-28..34).
                val network by CompanionRideRuntime.network.snapshot.collectAsState()
                val mapSource = remember {
                    MapStyleConfig.forBuild(
                        isDebug = BuildConfig.DEBUG,
                        prodStyleUrl = BuildConfig.MAP_STYLE_URL,
                        prodAttribution = BuildConfig.MAP_ATTRIBUTION,
                    )
                }
                var rendererFailed by remember { mutableStateOf(false) }
                var quotaExceeded by remember { mutableStateOf(false) }
                var tileAvailable by remember { mutableStateOf(true) }
                val availability = MapAvailabilityRule.evaluate(
                    MapAvailabilityFacts(
                        network = network,
                        source = mapSource,
                        rendererReady = !rendererFailed,
                        quotaExceeded = quotaExceeded,
                        tileAvailable = tileAvailable,
                    ),
                )
                val showMap = availability == MapAvailability.Ready
                val moving = (state.speed as? SpeedValue.Digits)?.kmh?.let { it > 0 } ?: false
                val mapContent: (@Composable () -> Unit)? =
                    if (!mapSource.missingKey && !rendererFailed) {
                        {
                            MapScreen(
                                source = mapSource,
                                moving = moving,
                                networkUp = network.state == NetworkState.UP,
                                position = state.mapPosition,
                                tone = state.mapTone,
                                tileAccessAvailable = {
                                    val snapshot = CompanionRideRuntime.network.snapshot.value
                                    snapshot.state == NetworkState.UP &&
                                        snapshot.tileAccess == TileAccess.AVAILABLE
                                },
                                onRendererFailed = { rendererFailed = true },
                                onQuotaExceeded = { quotaExceeded = true },
                                onMapLoadFailed = { tileAvailable = false },
                                onMapLoaded = { tileAvailable = true },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    } else {
                        null
                    }
                LaunchedEffect(state.brightnessPercent) {
                    RideWindowRule.applyBrightness(windowPort, state.brightnessPercent)
                }
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = LocalVeloColors.current.background,
                ) {
                    RideScreen(
                        state = state,
                        actions = ride.actions,
                        onDrawn = ride::onDrawn,
                        onOverlap = ride::onOverlap,
                        mapAttribution = mapSource.attribution,
                        mapAvailable = showMap,
                        mapContent = mapContent,
                        cardContent = { resident ->
                            val notification = state.notification
                            val call = state.call
                            val missed = state.missedCall
                            val media = state.media
                            when {
                                resident.kind == ResidentKind.Notification && notification != null ->
                                    NotificationCard(
                                        card = notification,
                                        highContrast = state.highContrast,
                                        onSwipeDismiss = ride::dismissNotificationBySwipe,
                                    )

                                resident.kind == ResidentKind.Call && call != null ->
                                    CallCard(card = call, highContrast = state.highContrast)

                                resident.kind == ResidentKind.MissedCall && missed != null ->
                                    MissedCallCard(card = missed, highContrast = state.highContrast)

                                resident.kind == ResidentKind.Media && media != null ->
                                    MediaCard(
                                        card = media,
                                        highContrast = state.highContrast,
                                        onCommand = { command ->
                                            ride.actions.onMediaCommand?.invoke(command)
                                        },
                                        onTap = { ride.actions.onMediaCardTap?.invoke() },
                                    )

                                else -> CenterCardStub(
                                    lines = if (longCard) LONG_CARD_LINES else 0,
                                    highContrast = state.highContrast,
                                )
                            }
                        },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Возврат на экран (в том числе из системных настроек): состояние снова
        // публикуется, как только экран снова рисуется (E02-REQ-144), и доступ
        // перечитывается без запросов (E02-REQ-132, 141; ADR-011).
        graph?.onScreenOn(true)
        graph?.refreshAccess()
    }

    override fun onPause() {
        graph?.onScreenOn(false)
        super.onPause()
    }

    override fun onDestroy() {
        graph?.stop()
        graph = null
        super.onDestroy()
    }

    /** Единственное действие деградации: системные настройки приложения, без диалога. */
    private fun openAppSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null),
        )
        startActivity(intent)
    }

    companion object {

        /** Проверочные флаги эмулятора; в release их никто не выставляет. */
        const val EXTRA_DEMO_CARD: String = "demo_card"

        /** Полоса плеера без содержимого: проверка её места, а не трека (E02-REQ-49). */
        const val EXTRA_DEMO_STRIP: String = "demo_strip"

        const val EXTRA_VERSION_INCOMPATIBLE: String = "version_incompatible"

        const val EXTRA_NO_LINK: String = "no_link"

        /** Высокий контраст: 24dp раствор и 2dp линии полосы карты (E02-REQ-60). */
        const val EXTRA_HIGH_CONTRAST: String = "high_contrast"

        /** Только debug: включить демо-фейк вместо живого потока из линка. */
        const val EXTRA_DEMO_STREAM: String = "demo_stream"

        /** Только debug вместе с `demo_stream`: стоячие 0 км/ч для скриншота. */
        const val EXTRA_STATIONARY: String = "stationary"

        /** Только debug вместе с `demo_stream`: stale-пауза и свежий кадр. */
        const val EXTRA_DEMO_STALE: String = "demo_stale"

        /** Только debug вместе с `demo_stream`: `ride_control(end)` на экране. */
        const val EXTRA_DEMO_END: String = "demo_end"

        /** Только debug вместе с `demo_stream`: один `notification` с `verdict = 2`. */
        const val EXTRA_DEMO_FILTER: String = "demo_filter"

        /** Только debug вместе с `demo_stream`: сценарий карточки уведомления. */
        const val EXTRA_DEMO_NOTIFICATION: String = "demo_notification"

        /** Только debug вместе с `demo_stream`: сценарий карточки плеера E05 s01. */
        const val EXTRA_DEMO_MEDIA: String = "demo_media"

        /** Только debug вместе с `demo_stream`: движущийся ряд `position` для карты E03 s02. */
        const val EXTRA_DEMO_POSITION: String = "demo_position"

        /** Только debug вместе с `demo_stream`: fallback, затем возврат primary >300 м (E03 s03). */
        const val EXTRA_DEMO_FALLBACK: String = "demo_fallback"

        /** Только debug: держать нули до первого кадра дольше 1 с для скриншота (E02-REQ-135). */
        const val EXTRA_DEMO_ZEROS: String = "demo_zeros"

        /**
         * Длинный текст в карточке: проверка предела налезания на эмуляторе
         * (E02-REQ-74). Содержимое карточки остаётся каркасом `E02-AS-2`.
         */
        const val EXTRA_LONG_CARD: String = "long_card"

        /**
         * Сколько строк-заполнителей рисует каркас в этой проверке.
         *
         * Двенадцать строк кеглем темы — это ≈400dp: выше бюджета и на эталонной
         * высоте (342dp), и на низком экране (262dp), поэтому кламп виден и на
         * скриншоте, и в дампе границ.
         */
        const val LONG_CARD_LINES: Int = 12
    }
}
