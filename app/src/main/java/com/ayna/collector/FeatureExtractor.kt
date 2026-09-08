package com.ayna.collector

import kotlin.math.ln

/**
 * Özellik motoru — bir günün oturumlarından katalog sinyallerini hesaplar.
 * GÜNCEL: "uygulama daralması" artık kategori değil, SPESİFİK UYGULAMA (package)
 * düzeyinde entropiyle ölçülür. Böylece kullanıcı Instagram'dan TikTok'a
 * kayınca da (aynı kategori) daralma yakalanır.
 * Veri cihazda işlenir; ham oturumlar dışarı gönderilmez.
 */
object FeatureExtractor {

    fun extractDaily(sessions: List<Session>): DailyFeatures {
        if (sessions.isEmpty())
            return DailyFeatures(0.0, 0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0)

        val total = sessions.sumOf { it.minutes }.coerceAtLeast(1e-9)
        val entMin = sessions.filter { it.category.isEntertainment }.sumOf { it.minutes }
        val commMin = sessions.filter { it.category == Category.COMMUNICATION }.sumOf { it.minutes }

        // uygulama (package) düzeyi entropi
        val byApp = sessions.groupBy { it.pkg }.mapValues { e -> e.value.sumOf { it.minutes } }
        val entropy = shannon(byApp.values.map { it / total })

        val entSessions = sessions.filter { it.category.isEntertainment }
        val longBlocks = entSessions.count { it.minutes >= 30.0 }
        val maxSession = sessions.maxOf { it.minutes }
        val nightMin = sessions.filter { it.startHour < 6 }.sumOf { it.minutes }

        val tiny = entSessions.count { it.minutes < 2.0 }
        val immediateReturn = if (entSessions.isEmpty()) 0.0 else tiny.toDouble() / entSessions.size

        val activeHours = (total / 60.0).coerceAtLeast(1e-9)
        val launchesPerHour = sessions.size / activeHours
        val meanSession = sessions.map { it.minutes }.average()

        return DailyFeatures(
            entertainmentShare = entMin / total,
            longBlocks = longBlocks,
            nightMinutes = nightMin,
            meanSession = meanSession,
            maxSession = maxSession,
            appEntropy = entropy,
            immediateReturn = immediateReturn,
            launchesPerHour = launchesPerHour,
            commShare = commMin / total
        )
    }

    private fun shannon(shares: List<Double>): Double =
        -shares.filter { it > 0.0 }.sumOf { p -> p * (ln(p) / ln(2.0)) }
}