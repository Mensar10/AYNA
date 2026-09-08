package com.ayna.collector

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters

/**
 * Her gün arka planda çalışıp o günün özelliklerini kaydeder.
 * Böylece kullanıcı uygulamayı açmasa bile geçmiş birikmeye devam eder.
 * MainActivity bunu günde bir kez çalışacak şekilde planlar.
 */
class DailyWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result {
        val ctx = applicationContext
        if (!UsageAccess.hasUsageAccess(ctx)) return Result.success()
        val end = System.currentTimeMillis()
        val start = end - 24L * 60 * 60 * 1000
        val sessions = UsageCollector.collectSessions(ctx, start, end)
        HistoryStore.upsertDay(ctx, HistoryStore.today(), FeatureExtractor.extractDaily(sessions))
        return Result.success()
    }
}
