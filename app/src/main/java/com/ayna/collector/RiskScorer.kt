package com.ayna.collector

import kotlin.math.sqrt

/**
 * Skorlama katmanı (Kotlin portu) — Python score_day / JS scoreDay ile
 * birebir aynı mantık. Cihazda çalışır; ham veri dışarı çıkmaz.
 *
 * Her sinyal kişinin İLK HAFTADAKİ kendi baz çizgisine göre z-skoruyla
 * değerlendirilir (mutlak eşik yok). Böylece her günlük özellik otomatik
 * bir "trend/kayma" dedektörüne dönüşür.
 */
object RiskScorer {

    data class Signal(
        val key: String, val name: String, val dir: String, val w: Int,
        val human: String, val sub: String
    )

    // Ad / yön / ağırlık / insan-dili — JS SIGNALS ile aynı.
    val SIGNALS = listOf(
        Signal("entertainment_share", "Eğlence payı", "up", 3,
            "Boş vaktinin çoğu oyun ve sosyal medyaya gidiyor", "eğlence payı ↑"),
        Signal("long_blocks", "Uzun bloklar", "up", 3,
            "Uzun, kesintisiz oturumların arttı", "uzun bloklar ↑"),
        Signal("night_minutes", "Gece kullanımı", "up", 3,
            "Gece geç saatlerde daha çok kullanıyorsun", "gece kullanımı ↑"),
        Signal("mean_session", "Oturum trendi", "up", 3,
            "Oturumların giderek uzuyor", "oturum trendi ↑"),
        Signal("ema_mood", "Ruh hali", "down", 3,
            "Kendini son günlerde daha düşük hissediyorsun", "ruh hali ↓"),
        Signal("ema_escape", "Kaçış motifi", "up", 3,
            "Çoğu zaman kaçmak için açıyorsun", "kaçış motifi ↑"),
        Signal("app_entropy", "Uygulama daralması", "down", 2,
            "Kullanımın tek bir uygulamaya daralıyor", "daralma ↓"),
        Signal("max_session", "En uzun oturum", "up", 2,
            "Tek seferde çok uzun kaldığın bir oturum oldu", "en uzun oturum ↑"),
        Signal("immediate_return", "Anında geri dönüş", "up", 2,
            "Kapattıktan hemen sonra tekrar açıyorsun", "anında dönüş ↑"),
        Signal("launches_per_hour", "Kompulsif açma", "up", 2,
            "Telefonu sık sık, dürtüsel açıyorsun", "kompulsif açma ↑"),
        Signal("comm_share", "Sosyal geri çekilme", "down", 2,
            "Arkadaşlarınla mesajlaşman azaldı", "sosyal ↓")
    )

    const val Z_MAX = 2.5

    /**
     * DailyFeatures + (opsiyonel) EMA -> motorun beklediği özellik haritası.
     * Geçmiş günler için EMA bilinmez; nötr varsayılan (mood=3, escape=0) kullanılır.
     * Yalnızca kullanıcının anket cevapladığı GÜN gerçek EMA taşır.
     */
    fun featureMap(f: DailyFeatures, emaMood: Double = 3.0, emaEscape: Double = 0.0):
            Map<String, Double> = mapOf(
        "entertainment_share" to f.entertainmentShare,
        "long_blocks" to f.longBlocks.toDouble(),
        "night_minutes" to f.nightMinutes,
        "mean_session" to f.meanSession,
        "max_session" to f.maxSession,
        "app_entropy" to f.appEntropy,
        "immediate_return" to f.immediateReturn,
        "launches_per_hour" to f.launchesPerHour,
        "comm_share" to f.commShare,
        "ema_mood" to emaMood,
        "ema_escape" to emaEscape
    )

    fun buildBaseline(feats: List<Map<String, Double>>, n: Int):
            Map<String, Pair<Double, Double>> {
        val b = HashMap<String, Pair<Double, Double>>()
        for (s in SIGNALS) {
            val v = feats.take(n).map { it[s.key]!! }
            b[s.key] = Pair(mean(v), pstd(v))
        }
        return b
    }

    data class Fired(val human: String, val sub: String, val lvl: String, val c: Double)
    data class DayScore(val score: Double, val fired: List<Fired>)

    fun scoreDay(feat: Map<String, Double>, base: Map<String, Pair<Double, Double>>): DayScore {
        var num = 0.0; var den = 0.0
        val fired = ArrayList<Fired>()
        for (s in SIGNALS) {
            val (m, sd) = base[s.key]!!
            val c = comp(feat[s.key]!!, m, sd, s.dir)
            num += s.w * c; den += s.w
            if (c >= 0.5) fired.add(Fired(s.human, s.sub, if (c >= 0.75) "high" else "watch", c))
        }
        fired.sortByDescending { it.c }
        return DayScore(100.0 * num / den, fired)
    }

    /** 3 günlük hareketli ortalama (yumuşatma / kalıcılık). */
    fun smooth(a: List<Double>): List<Double> =
        a.indices.map { i -> mean(a.subList(maxOf(0, i - 2), i + 1)) }

    fun levelOf(v: Double): String = if (v < 35) "calm" else if (v < 62) "watch" else "high"

    private fun mean(a: List<Double>) = a.sum() / a.size
    private fun pstd(a: List<Double>): Double {
        val m = mean(a)
        val s = sqrt(a.map { (it - m) * (it - m) }.sum() / a.size)
        return if (s == 0.0) 1e-6 else s
    }
    private fun comp(v: Double, m: Double, sd: Double, dir: String): Double {
        var z = (v - m) / sd
        if (dir == "down") z = -z
        return maxOf(0.0, minOf(1.0, z / Z_MAX))
    }
}