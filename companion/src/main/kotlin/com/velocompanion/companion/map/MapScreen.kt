package com.velocompanion.companion.map

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.velocompanion.companion.ride.MapPositionRule
import com.velocompanion.companion.ride.MapTone
import com.velocompanion.companion.ride.RideMapPosition
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.maps.renderer.MapRenderer

internal const val MAP_VIEW_TAG: String = "map-view"

/**
 * Владелец `MapView` и его жизненного цикла (E03-REQ-04, 05, 22, 47).
 *
 * Живёт внутри полосы карты, но сам владеет нативным видом: создаёт его,
 * вызывает `onCreate/onStart/onResume/onPause/onStop/onDestroy` по жизненному
 * циклу экрана поездки и загружает стиль из [MapStyleSource]. Жесты, компас,
 * логотип и встроенная атрибуция выключены — атрибуция рисуется в
 * зарезервированном углу полосы, а не контролом карты; предзагрузка тайлов
 * выключена (`prefetchesTiles=false`). Ошибка инициализации рендерера не
 * роняет экран: она сообщается наверх, и полоса показывает «Нет карты».
 *
 * Тон и атрибуция рисуются в [com.velocompanion.companion.ride.ui.MapBandSlot]
 * поверх этого вида; при смене тона `MapView` не пересоздаётся.
 */
@Composable
fun MapScreen(
    source: MapStyleSource,
    moving: Boolean,
    networkUp: Boolean,
    position: RideMapPosition,
    tone: MapTone,
    tileAccessAvailable: () -> Boolean,
    onRendererFailed: () -> Unit,
    onQuotaExceeded: () -> Unit,
    onMapLoadFailed: () -> Unit,
    onMapLoaded: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner: LifecycleOwner = LocalLifecycleOwner.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val quotaCallback = rememberUpdatedState(onQuotaExceeded)
    val failureCallback = rememberUpdatedState(onRendererFailed)

    val httpClient = remember(source.styleUrl, source.cacheLimitMb) {
        runCatching {
            MapRuntime.install(
                context = context,
                source = source,
                networkAvailable = tileAccessAvailable,
                onQuotaExceeded = { mainHandler.post { quotaCallback.value() } },
            )
        }.getOrNull()
    }

    val mapView: MapView? = remember(httpClient) {
        if (httpClient == null) {
            null
        } else {
            runCatching {
                MapView(
                    context,
                    MapLibreMapOptions().setPrefetchesTiles(false),
                ).also { view -> view.onCreate(null) }
            }.getOrNull()
        }
    }

    LaunchedEffect(httpClient, mapView) {
        if (httpClient == null || mapView == null) {
            failureCallback.value()
        }
    }

    if (httpClient == null || mapView == null) return

    val plan = remember(position, tone) { MapPositionRule.plan(position, tone) }
    var mapRef by remember { mutableStateOf<MapLibreMap?>(null) }
    var styleRef by remember { mutableStateOf<Style?>(null) }
    var mapHeightPx by remember { mutableIntStateOf(0) }

    // Ride line and camera: the accepted position plan is applied to the
    // loaded style; style reloads (network return) re-create the layers.
    LaunchedEffect(styleRef, plan, mapHeightPx) {
        val map = mapRef ?: return@LaunchedEffect
        val style = styleRef ?: return@LaunchedEffect
        runCatching {
            MapPositionLayers.apply(map, style, plan, mapHeightPx)
        }.onFailure { failureCallback.value() }
    }

    // Map view lifecycle follows the ride Activity's lifecycle owner.
    DisposableEffect(lifecycleOwner, mapView) {
        var started = false
        var resumed = false
        fun startIfNeeded() {
            if (!started) {
                started = true
                runCatching { mapView.onStart() }
            }
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> startIfNeeded()
                Lifecycle.Event.ON_RESUME -> {
                    startIfNeeded()
                    if (!resumed) {
                        resumed = true
                        runCatching { mapView.onResume() }
                    }
                }

                Lifecycle.Event.ON_PAUSE -> {
                    if (resumed) {
                        resumed = false
                        runCatching { mapView.onPause() }
                    }
                }

                Lifecycle.Event.ON_STOP -> {
                    if (started) {
                        started = false
                        runCatching { mapView.onStop() }
                    }
                }

                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        val current = lifecycleOwner.lifecycle.currentState
        if (current.isAtLeast(Lifecycle.State.STARTED)) startIfNeeded()
        if (current.isAtLeast(Lifecycle.State.RESUMED) && !resumed) {
            resumed = true
            runCatching { mapView.onResume() }
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { mapView.onStop() }
            runCatching { mapView.onDestroy() }
        }
    }

    // Renderer callbacks: load outcome and failure become availability facts.
    DisposableEffect(mapView) {
        val styleLoaded = MapView.OnDidFinishLoadingStyleListener { onMapLoaded() }
        val mapFailed = MapView.OnDidFailLoadingMapListener { _ -> onMapLoadFailed() }
        mapView.addOnDidFinishLoadingStyleListener(styleLoaded)
        mapView.addOnDidFailLoadingMapListener(mapFailed)
        onDispose {
            mapView.removeOnDidFinishLoadingStyleListener(styleLoaded)
            mapView.removeOnDidFailLoadingMapListener(mapFailed)
        }
    }

    // Load the style from the seam URL once the map object is ready.
    LaunchedEffect(mapView, source.styleUrl) {
        val url = source.styleUrl ?: return@LaunchedEffect
        mapView.getMapAsync { map ->
            mapRef = map
            runCatching {
                configureForRide(map)
                map.setStyle(Style.Builder().fromUri(url)) { style -> styleRef = style }
            }.onFailure { failureCallback.value() }
        }
    }

    // Network restored: re-apply the style so failed/offline requests resume
    // without a rider action (E03-REQ-33).
    var wasNetworkUp by remember { mutableStateOf(networkUp) }
    LaunchedEffect(mapView, networkUp, source.styleUrl) {
        if (networkUp && !wasNetworkUp) {
            val url = source.styleUrl
            if (url != null) {
                mapView.getMapAsync { map ->
                    mapRef = map
                    runCatching {
                        map.setStyle(Style.Builder().fromUri(url)) { style -> styleRef = style }
                    }.onFailure { failureCallback.value() }
                }
            }
        }
        wasNetworkUp = networkUp
    }

    // Screen on/off drives redraw policy; moving vs stationary drives 15/5 fps.
    var screenOn by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> screenOn = true
                Lifecycle.Event.ON_PAUSE -> screenOn = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(mapView, moving, screenOn) {
        runCatching { applyFramePolicy(mapView, moving, screenOn) }
    }

    AndroidView(
        factory = { mapView },
        modifier = modifier
            .onSizeChanged { mapHeightPx = it.height }
            .testTag(MAP_VIEW_TAG),
    )
}

/** Gestures and controls are off in the ride layout (E03-REQ-18, 19). */
private fun configureForRide(map: MapLibreMap) {
    map.uiSettings.apply {
        setAllGesturesEnabled(false)
        setCompassEnabled(false)
        setLogoEnabled(false)
        setAttributionEnabled(false)
    }
    map.cameraPosition = CameraPosition.Builder()
        .target(LatLng(DEFAULT_LATITUDE, DEFAULT_LONGITUDE))
        .zoom(DEFAULT_ZOOM)
        .build()
}

/** Applies the pure [MapFramePolicy] to the native view; never redraws off-screen. */
internal fun applyFramePolicy(mapView: MapView, moving: Boolean, screenOn: Boolean) {
    if (!screenOn) {
        mapView.setRenderingRefreshMode(MapRenderer.RenderingRefreshMode.WHEN_DIRTY)
        return
    }
    mapView.setRenderingRefreshMode(MapRenderer.RenderingRefreshMode.CONTINUOUS)
    mapView.setMaximumFps(MapFramePolicy.maxFps(moving = moving, screenOn = true))
}

private const val DEFAULT_LATITUDE: Double = 20.0
private const val DEFAULT_LONGITUDE: Double = 0.0
private const val DEFAULT_ZOOM: Double = 1.0
