package com.ayna.collector

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import android.provider.Settings

/**
 * KULLANIM ERİŞİMİ İZNİ — en kritik ve en çok hata yapılan kısım.
 *
 * UsageStatsManager, normal bir runtime izni DEĞİLDİR. Kullanıcıyı
 * requestPermissions() ile isteyemezsin; onu Ayarlar > Özel uygulama
 * erişimi > Kullanım erişimi ekranına yönlendirmen ve orada elle açmasını
 * sağlaman gerekir. Verilip verilmediğini de AppOpsManager ile kontrol edersin.
 */
object UsageAccess {

    /** İzin verilmiş mi? Her veri çekme denemesinden ÖNCE çağır. */
    fun hasUsageAccess(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /** Kullanıcıyı izin ekranına götür. Dönüşte hasUsageAccess() ile tekrar kontrol et. */
    fun openUsageAccessSettings(context: Context) {
        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}