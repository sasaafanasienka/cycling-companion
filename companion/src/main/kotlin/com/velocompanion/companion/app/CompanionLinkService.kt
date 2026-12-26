package com.velocompanion.companion.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.velocompanion.companion.R
import com.velocompanion.companion.platform.RuntimePermissions
import com.velocompanion.companion.platform.companionForegroundServiceTypes
import com.velocompanion.companion.ride.CompanionRideRuntime
import com.velocompanion.companion.ui.CompanionActivity

/**
 * Единственный foreground-сервис `companion` (E01-REQ-83/88, ADR-010).
 *
 * Тип `connectedDevice`: сервис держит линк с основным телефоном, но не
 * использует локацию, микрофон, камеру или синхронизацию. Исключение —
 * rider-owned `minimal-fallback`: пока режим активен, связи нет и локация
 * разрешена, сервис добавляет guarded тип `location` (E03-REQ-86/87) и
 * возвращается к `connectedDevice`, когда режим выключен или связь вернулась.
 * Уведомление постоянное (`ongoing`) на канале `IMPORTANCE_LOW` и показывает
 * состояние связи и заряд основного телефона, когда тот пришёл в телеметрии.
 * `companion` не берёт wakelock — экран держится флагом `FLAG_KEEP_SCREEN_ON`
 * на Activity.
 *
 * Сервис стартует при открытии приложения и останавливается вместе с графом
 * связи; он не переживает явный выход райдера.
 */
class CompanionLinkService : Service() {

    private var state: CompanionNotificationState = CompanionNotificationState()

    /** `true` once E01's link path has started the service; a fallback-only start has `false`. */
    private var linkStarted: Boolean = false

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_UPDATE -> {
                linkStarted = true
                state = CompanionNotificationState(
                    hasLink = intent.getBooleanExtra(EXTRA_HAS_LINK, state.hasLink),
                    primaryBatteryPercent = intent.getIntExtra(EXTRA_BATTERY, NO_BATTERY)
                        .takeIf { it in 0..100 },
                )
            }

            ACTION_REFRESH -> Unit
        }
        val fallbackLocation = CompanionRideRuntime.fallbackLocationActive && locationPermissionGranted()
        // A fallback-only service that is no longer needed stops; an E01-owned
        // service stays and only its type changes back to connectedDevice.
        if (intent?.action == ACTION_REFRESH && !fallbackLocation && !linkStarted) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        ensureChannel()
        val spec = CompanionNotificationContent.spec(state)
        val builder = NotificationCompat.Builder(this, spec.channelId)
            .setSmallIcon(spec.smallIconRes)
            .setContentTitle(getString(spec.titleRes))
            .setContentText(notificationText(spec))
            .setOngoing(spec.ongoing)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent())
        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                builder.build(),
                foregroundServiceTypes(fallbackLocation),
            )
        } catch (refused: RuntimeException) {
            // Система может запретить FGS (нет BLE-разрешения на API 34 или
            // старт из фона): линк и онбординг продолжают жить без уведомления.
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    private fun locationPermissionGranted(): Boolean =
        ContextCompat.checkSelfPermission(this, RuntimePermissions.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this, RuntimePermissions.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * E03-REQ-87: the guarded `location` type is added only with the fallback.
     * If BLE connect permission is denied, `connectedDevice` is not usable on
     * API 34+; the location-only type still keeps the own-GNSS fallback legal
     * (the E01 link start is refused anyway, so no second FGS is created).
     */
    private fun foregroundServiceTypes(fallbackLocation: Boolean): Int {
        if (!fallbackLocation) return companionForegroundServiceTypes(locationFallback = false)
        val bleConnect = ContextCompat.checkSelfPermission(this, RuntimePermissions.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED
        return companionForegroundServiceTypes(
            locationFallback = true,
            connectedDeviceAvailable = bleConnect,
        )
    }

    private fun notificationText(spec: CompanionNotificationSpec): String = when (spec.textRes) {
        R.string.notification_companion_connected_battery ->
            getString(spec.textRes, spec.batteryPercent ?: 0)

        else -> getString(spec.textRes)
    }

    private fun openAppIntent(): PendingIntent {
        val intent = Intent(this, CompanionActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(
            this,
            REQUEST_OPEN_APP,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun ensureChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CompanionNotificationContent.CHANNEL_ID,
            getString(R.string.notification_channel_companion),
            when (CompanionNotificationImportance.LOW) {
                CompanionNotificationImportance.LOW -> NotificationManager.IMPORTANCE_LOW
            },
        ).apply {
            setShowBadge(false)
            description = getString(R.string.notification_companion_connecting)
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        const val NOTIFICATION_ID: Int = 7107
        private const val REQUEST_OPEN_APP: Int = 7110
        private const val ACTION_UPDATE: String = "com.velocompanion.companion.action.LINK_NOTIFICATION"
        private const val ACTION_REFRESH: String = "com.velocompanion.companion.action.LINK_NOTIFICATION_REFRESH"
        private const val EXTRA_HAS_LINK: String = "has_link"
        private const val EXTRA_BATTERY: String = "battery"
        private const val NO_BATTERY: Int = -1

        /** Start or update the ongoing notification with the latest link/battery facts. */
        fun update(context: Context, state: CompanionNotificationState) {
            send(context, state)
        }

        /**
         * Recompute the foreground-service type without changing the link/battery
         * facts. Called by the ride screen's fallback power callback (E03-REQ-87).
         */
        fun refresh(context: Context) {
            val intent = Intent(context, CompanionLinkService::class.java)
                .setAction(ACTION_REFRESH)
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (refused: RuntimeException) {
                // Background restrictions must not crash the fallback source.
            }
        }

        /** Remove the ongoing notification and stop the service. */
        fun stop(context: Context) {
            // While the rider's fallback runs, the location type is the reason
            // the one service is alive; E01's stop must not kill it. The ride
            // screen's false callback ends it when the fallback is over.
            if (CompanionRideRuntime.fallbackLocationActive) {
                refresh(context)
                return
            }
            try {
                context.stopService(Intent(context, CompanionLinkService::class.java))
            } catch (ignored: RuntimeException) {
                // Already stopped — that is the desired result.
            }
        }

        private fun send(context: Context, state: CompanionNotificationState) {
            val intent = Intent(context, CompanionLinkService::class.java)
                .setAction(ACTION_UPDATE)
                .putExtra(EXTRA_HAS_LINK, state.hasLink)
                .putExtra(EXTRA_BATTERY, state.primaryBatteryPercent ?: NO_BATTERY)
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (refused: RuntimeException) {
                // Background start restrictions must not crash the link or the app.
            }
        }
    }
}
