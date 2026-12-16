package com.velocompanion.primary.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.velocompanion.primary.R

/**
 * Минимальный foreground-сервис поездки `primary` (E01-REQ-105/106).
 *
 * Он несёт единственное, что нужно этой истории, — ongoing-уведомление на
 * канале `IMPORTANCE_LOW` с действием «Закончить поездку». Нажатие приходит в
 * [onStartCommand] и вызывает [PrimaryRideSessionBridge.onEndRide]: граф шлёт
 * `ride_control(end)`, останавливает поток и гасит сервис. Энергоконверт
 * (тип сервиса, допустимые wakelock'и, экран батареи) живёт в ADR-010 и s07;
 * здесь сервис — единственный FGS приложения.
 *
 * Уведомление собирается из [RideNotificationContent], поэтому JVM-тест видит
 * то же действие, что и шторка.
 */
class RideSessionService : Service() {

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == RideNotificationContent.ACTION_END_RIDE) {
            PrimaryRideSessionBridge.onEndRide?.invoke()
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        createChannel()
        val spec = RideNotificationContent.spec()
        val endIntent = Intent(this, RideSessionService::class.java)
            .setAction(RideNotificationContent.ACTION_END_RIDE)
        val endPendingIntent = PendingIntent.getService(
            this,
            REQUEST_END_RIDE,
            endIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(this, spec.channelId)
            .setSmallIcon(spec.smallIconRes)
            .setContentTitle(getString(spec.titleRes))
            .setContentText(getString(spec.textRes))
            .setOngoing(spec.ongoing)
            .setOnlyAlertOnce(true)
        spec.actions.forEach { action ->
            builder.addAction(spec.smallIconRes, getString(action.titleRes), endPendingIntent)
        }

        val types = if (
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE or
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        } else {
            // Без разрешения на локацию сервис остаётся связным FGS: поток не
            // получит фиксов, но «Закончить поездку» должно работать (INV-5).
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        }
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, builder.build(), types)
        } catch (refused: RuntimeException) {
            // Android 12+ может запретить старт из фона; поток при этом уже
            // живёт в процессе, а уведомление появится при следующей попытке.
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun createChannel() {
        val spec = RideNotificationContent.spec()
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            spec.channelId,
            getString(spec.channelNameRes),
            when (spec.importance) {
                RideNotificationImportance.LOW -> NotificationManager.IMPORTANCE_LOW
            },
        ).apply {
            setShowBadge(false)
            description = getString(spec.textRes)
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        const val NOTIFICATION_ID: Int = 7108
        private const val REQUEST_END_RIDE: Int = 7109

        /** Поднять/обновить уведомление сессии; безопасно из фона. */
        fun start(context: Context) {
            val intent = Intent(context, RideSessionService::class.java)
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (refused: RuntimeException) {
                // Запрет старта из фона не должен ронять поток: сессия живёт,
                // уведомление — только орган конца поездки (INV-5).
            }
        }

        /** Снять уведомление и остановить сервис. */
        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, RideSessionService::class.java))
            } catch (ignored: RuntimeException) {
                // Сервис уже остановлен — это и был желаемый результат.
            }
        }
    }
}

/**
 * Мост между уведомлением сервиса и живым графом `primary`.
 *
 * Сервис не владеет линком и метриками: он только передаёт нажатие «Закончить
 * поездку» в тот граф, который сейчас ведёт сессию. Без графа (процесс поднят
 * ради действия, сессии уже нет) вызов — no-op.
 */
object PrimaryRideSessionBridge {
    @Volatile
    var onEndRide: (() -> Unit)? = null
}
