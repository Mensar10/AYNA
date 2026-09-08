package com.ayna.collector

import java.util.Calendar

/**
 * Kategori — Python motorundaki CATEGORIES ile birebir aynı.
 * "Eğlence" saydıklarımız (oyun + sosyal) isEntertainment ile işaretli.
 */
enum class Category(val key: String, val isEntertainment: Boolean) {
    GAME("game", true),
    SOCIAL("social", true),
    COMMUNICATION("communication", false),
    PRODUCTIVE("productive", false),
    OTHER("other", false);
}

/**
 * Tek bir uygulama kullanımı oturumu.
 * Python tarafındaki Session ile aynı sözleşme: kategori + başlangıç + bitiş.
 * UsageStatsManager'ın ön plan/arka plan olay çiftlerinden üretilir.
 */
data class Session(
    val pkg: String,
    val category: Category,
    val startMs: Long,
    val endMs: Long
) {
    val durationMs: Long get() = endMs - startMs
    val minutes: Double get() = durationMs / 60_000.0

    /** Oturumun başladığı saat (0-23) — gece kullanımı sinyali için. */
    val startHour: Int
        get() = Calendar.getInstance().apply { timeInMillis = startMs }
            .get(Calendar.HOUR_OF_DAY)
}

/**
 * Bir güne ait hesaplanmış özellikler.
 * Alan adları Python motorunun daily_features() çıktısıyla eşleşir; böylece
 * skorlama katmanı (baz çizgisi + risk skoru) iki tarafta da aynı kalır.
 * ema_mood ve ema_escape ayrıca anket katmanından gelir (burada yok).
 */
data class DailyFeatures(
    val entertainmentShare: Double,   // ↑ risk
    val longBlocks: Int,              // ↑ risk  (≥30 dk eğlence oturumu)
    val nightMinutes: Double,         // ↑ risk  (00:00-06:00)
    val meanSession: Double,          // ↑ risk  (oturum uzunluğu trendi)
    val maxSession: Double,           // ↑ risk
    val appEntropy: Double,           // ↓ risk  (daralma)
    val immediateReturn: Double,      // ↑ risk
    val launchesPerHour: Double,      // ↑ risk
    val commShare: Double             // ↓ risk  (sosyal geri çekilme)
)