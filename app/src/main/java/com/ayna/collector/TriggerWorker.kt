package com.ayna.collector

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.Calendar

/**
 * JITAI tetik işçisi (Nahum-Shani vd., 2018; bkz. docs/KAYNAKCA.md).
 *
 * Her ~15 dakikada bir son 75 dakikalık kullanımı kontrol eder; uzun kesintisiz
 * bir eğlence bloğu ya da kompulsif açma örüntüsü görürse "doğru anda" nazik bir
 * hatırlatma gönderir. Amaç kullanıcıyı içeride tutmak değil, farkındalık yaratıp
 * dışarı yönlendirmektir. Aşırı bildirimi önlemek için:
 *   - son bildirimden en az 4 saat geçmiş olmalı,
 *   - gece 00:00–06:59 arası sessizdir.
 */
class TriggerWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {

    override fun doWork(): Result {
        val ctx = applicationContext
        if (!UsageAccess.hasUsageAccess(ctx)) return Result.success()

        val now = System.currentTimeMillis()
        val windowMs = 75L * 60 * 1000
        val sessions = UsageCollector.collectSessions(ctx, now - windowMs, now)
        val entMin = sessions.filter { it.category.isEntertainment }.sumOf { it.minutes }
        val launches = sessions.size

        // Uzun kesintisiz blok (≈45 dk) VEYA kompulsif açma (çok açılış + belirgin eğlence)
        val burst = entMin >= 45.0 || (launches >= 12 && entMin >= 25.0)
        if (!burst) return Result.success()

        // Kısma: son bildirimden en az 4 saat
        val prefs = ctx.getSharedPreferences("ayna_nudge", Context.MODE_PRIVATE)
        val last = prefs.getLong("last_nudge", 0L)
        if (now - last < 4L * 60 * 60 * 1000) return Result.success()

        // Gece sessiz saatleri
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        if (hour in 0..6) return Result.success()

        val msgs = listOf(
            "Bir süredir açıksın. Kısa bir mola — su iç, biraz esne, sonra devam.",
            "Uzunca bir blok oldu. Şu an ne yapmak istediğini bir düşün: gerçekten bu mu?",
            "Fark et: bir süredir aynı akıştasın. İki dakikalık bir ara dengeni korur."
        )
        NotificationHelper.nudge(ctx, msgs[((now / 60000) % msgs.size).toInt()])
        prefs.edit().putLong("last_nudge", now).apply()
        return Result.success()
    }
}
