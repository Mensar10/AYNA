package com.ayna.collector

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build

/**
 * Uygulamaları katalog kategorilerimize eşler.
 * Android'in kendi kategorisini (ApplicationInfo.category) temel alır,
 * ama Android'de "communication" kategorisi olmadığı için mesajlaşma
 * uygulamalarını override tablosuyla ayırırız (sosyal geri çekilme sinyali
 * için mesajlaşma ≠ feed kaydırma ayrımı önemli).
 */
class AppCategorizer(context: Context) {

    private val pm: PackageManager = context.packageManager

    // Bilinen uygulamalar için elle eşleme (Türkiye'de yaygın olanlar).
    // Genişletilebilir — v1 başlangıç seti.
    private val overrides: Map<String, Category> = mapOf(
        // İletişim (mesajlaşma)
        "com.whatsapp" to Category.COMMUNICATION,
        "org.telegram.messenger" to Category.COMMUNICATION,
        "com.google.android.apps.messaging" to Category.COMMUNICATION,
        "com.discord" to Category.COMMUNICATION,
        // Sosyal (feed / kısa video)
        "com.instagram.android" to Category.SOCIAL,
        "com.zhiliaoapp.musically" to Category.SOCIAL,     // TikTok
        "com.twitter.android" to Category.SOCIAL,
        "com.google.android.youtube" to Category.SOCIAL,
        "com.snapchat.android" to Category.SOCIAL,
        "com.facebook.katana" to Category.SOCIAL
    )

    fun categoryOf(pkg: String): Category {
        overrides[pkg]?.let { return it }
        return when (androidCategory(pkg)) {
            ApplicationInfo.CATEGORY_GAME -> Category.GAME
            ApplicationInfo.CATEGORY_SOCIAL -> Category.SOCIAL
            ApplicationInfo.CATEGORY_VIDEO,
            ApplicationInfo.CATEGORY_AUDIO -> Category.SOCIAL      // eğlence sayıyoruz
            ApplicationInfo.CATEGORY_PRODUCTIVITY -> Category.PRODUCTIVE
            else -> Category.OTHER
        }
    }

    private fun androidCategory(pkg: String): Int = try {
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getApplicationInfo(pkg, 0)
        }
        info.category                                   // API 26+; yoksa CATEGORY_UNDEFINED(-1)
    } catch (e: PackageManager.NameNotFoundException) {
        ApplicationInfo.CATEGORY_UNDEFINED
    }
}

/**
 * Gerçek cihazdan oturum toplar.
 *
 * queryEvents(), uygulama ön plana (MOVE_TO_FOREGROUND) ve arka plana
 * (MOVE_TO_BACKGROUND) geçtiğinde zaman damgalı olay verir. Bu olay
 * çiftlerini eşleyerek Session listesi kurarız — Python motorunun
 * beklediği yapının aynısı.
 */
object UsageCollector {

    fun collectSessions(context: Context, startMs: Long, endMs: Long): List<Session> {
        if (!UsageAccess.hasUsageAccess(context)) return emptyList()

        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val categorizer = AppCategorizer(context)
        val events = usm.queryEvents(startMs, endMs)

        val openSince = HashMap<String, Long>()     // paket -> ön plana geçiş zamanı
        val sessions = ArrayList<Session>()
        val e = UsageEvents.Event()

        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            @Suppress("DEPRECATION")
            when (e.eventType) {
                UsageEvents.Event.MOVE_TO_FOREGROUND ->
                    openSince[e.packageName] = e.timeStamp

                UsageEvents.Event.MOVE_TO_BACKGROUND -> {
                    val start = openSince.remove(e.packageName)
                    if (start != null && e.timeStamp > start) {
                        sessions.add(
                            Session(
                                pkg = e.packageName,
                                category = categorizer.categoryOf(e.packageName),
                                startMs = start,
                                endMs = e.timeStamp
                            )
                        )
                    }
                }
            }
        }
        // Çok kısa (<1 sn) gürültü oturumlarını ele
        return sessions.filter { it.durationMs >= 1000 }
    }
}