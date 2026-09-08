package com.ayna.collector

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

/**
 * Bildirim altyapısı — JITAI (bağlama duyarlı mikro-müdahale) hatırlatmaları için.
 * Bildirim, kullanıcıyı içeride tutmaya değil, nazikçe dışarı yönlendirmeye çalışır.
 */
object NotificationHelper {
    const val CHANNEL_ID = "ayna_nudge"

    fun createChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "Ayna hatırlatmaları",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "Uzun kesintisiz kullanımda nazik hatırlatmalar" }
            ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
    }

    fun nudge(ctx: Context, text: String) {
        createChannel(ctx)
        val launch = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val piFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        else PendingIntent.FLAG_UPDATE_CURRENT
        val pi = PendingIntent.getActivity(ctx, 0, launch, piFlags)

        val n = NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(ctx.applicationInfo.icon)
            .setContentTitle("Ayna")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pi)
            .build()

        // Android 13+ bildirim izni yoksa notify sessizce başarısız olabilir; güvenli sarmalıyoruz.
        try {
            NotificationManagerCompat.from(ctx).notify(1001, n)
        } catch (e: SecurityException) {
            // izin yok — sessizce geç
        }
    }
}
