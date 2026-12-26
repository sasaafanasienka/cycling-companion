package com.velocompanion.companion.map

import android.content.Context
import org.maplibre.android.LibraryLoaderProvider
import org.maplibre.android.MapLibre
import org.maplibre.android.ModuleProvider
import org.maplibre.android.ModuleProviderImpl
import org.maplibre.android.RenderingEngine
import org.maplibre.android.WellKnownTileServer
import org.maplibre.android.http.HttpRequest
import org.maplibre.android.offline.OfflineManager
import java.io.File

/**
 * Процессный владелец сети и кэша карты (E03-REQ-04, 22, 25, 38, ADR-013).
 *
 * MapLibre инициализируется один раз; его HTTP заменяется на
 * [MapTileHttpClient] через штатный `ModuleProvider.createHttpRequest()`, чтобы
 * тайлы, глифы, спрайты и стиль шли только собственным HTTP приложения, через
 * общий файловый кэш и с лимитом два одновременных запроса. Встроенный
 * ambient-кэш библиотеки тоже ограничен теми же 200 МБ; продуктовый кэш —
 * [TileCache] с ключами `z/x/y` без базы данных.
 */
object MapRuntime {

    private const val CACHE_DIR_NAME: String = "map-tiles"
    private const val AMBIENT_CACHE_LIMIT_BYTES: Long = MapStyleConfig.CACHE_LIMIT_MB * 1024L * 1024L

    @Volatile
    private var client: MapTileHttpClient? = null

    @Synchronized
    fun install(
        context: Context,
        source: MapStyleSource,
        networkAvailable: () -> Boolean,
        onQuotaExceeded: () -> Unit,
    ): MapTileHttpClient {
        val app = context.applicationContext
        val existing = client
        val current = if (existing == null || existing.cache.maxBytes != source.cacheLimitBytes) {
            existing?.shutdown()
            MapTileHttpClient(
                cache = TileCache(File(app.filesDir, CACHE_DIR_NAME), source.cacheLimitBytes),
                networkAvailable = networkAvailable,
                onQuotaExceeded = onQuotaExceeded,
            ).also { client = it }
        } else {
            existing.apply {
                this.networkAvailable = networkAvailable
                this.onQuotaExceeded = onQuotaExceeded
            }
        }

        if (!MapLibre.hasInstance()) {
            val delegate = ModuleProviderImpl()
            MapLibre.setModuleProvider(
                object : ModuleProvider {
                    override fun createHttpRequest(): HttpRequest =
                        (client ?: error("map runtime is not installed")).newRequest()

                    override fun createLibraryLoaderProvider(): LibraryLoaderProvider =
                        delegate.createLibraryLoaderProvider()
                },
            )
            // The reference phones are old (2017-2019) and the emulator has no
            // working Vulkan driver; OpenGL ES is the renderer baseline (ADR-013).
            MapLibre.getInstance(
                app,
                null,
                WellKnownTileServer.MapLibre,
                RenderingEngine.Type.OPENGL,
            )
        }

        // The renderer's internal ambient cache is separate from our file LRU;
        // bound it to the same 200 MB so the library cannot outgrow the budget.
        runCatching {
            OfflineManager.getInstance(app).setMaximumAmbientCacheSize(
                AMBIENT_CACHE_LIMIT_BYTES,
                object : OfflineManager.FileSourceCallback {
                    override fun onSuccess() = Unit
                    override fun onError(message: String) = Unit
                },
            )
        }
        return current
    }

    /** Текущий клиент (для проверок/жизненного цикла); `null` до установки. */
    fun client(): MapTileHttpClient? = client
}
