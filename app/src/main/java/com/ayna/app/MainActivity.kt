package com.ayna.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.content.Intent
import androidx.core.app.ActivityCompat
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.ayna.collector.*
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Gerçek uygulama.
 *
 * Mimari:  Kotlin (topla + günlük özellik + CİHAZDA kalıcı sakla)
 *          →  WebView'e günlük özellik GEÇMİŞİNİ gönderir
 *          →  arayüzdeki motor (ayna_uygulama.html) skor/denge/öneriyi hesaplar.
 *
 * Kotlin ham veriyi toplayıp saklar; skorlamayı arayüz motoru yapar (tek beyin).
 * Ham veri cihazdan çıkmaz.
 *
 * Kurulum: ayna_uygulama.html dosyasını app/src/main/assets/ altına koy.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var web: WebView
    private var pageReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        web = WebView(this)
        setContentView(web)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.addJavascriptInterface(Bridge(), "AndroidBridge")
        web.webChromeClient = WebChromeClient()
        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                pageReady = true
                refresh()
            }
        }
        web.loadUrl("file:///android_asset/ayna_uygulama.html")
        NotificationHelper.createChannel(this)
        requestNotifPermission()
        scheduleDaily()
        scheduleTrigger()
    }

    private fun requestNotifPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ActivityCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
        }
    }

    override fun onResume() {
        super.onResume()
        if (!UsageAccess.hasUsageAccess(this)) promptPermission() else refresh()
    }

    private fun promptPermission() {
        AlertDialog.Builder(this)
            .setTitle("Kullanım erişimi gerekli")
            .setMessage(
                "Ayna, boş vakit örüntünü yalnızca senin cihazında analiz eder. " +
                        "Bunun için 'Kullanım Erişimi' iznini vermen gerekiyor. Verilerin cihazından çıkmaz."
            )
            .setPositiveButton("Ayarlara git") { _, _ -> UsageAccess.openUsageAccessSettings(this) }
            .setNegativeButton("Şimdi değil", null)
            .show()
    }

    /** Günlük özellik geçmişini tazeleyip WebView'e gönderir (arka planda). */
    private fun refresh() {
        if (!pageReady || !UsageAccess.hasUsageAccess(this)) return
        Thread {
            val days = 90
            val dayMs = 24L * 60 * 60 * 1000
            val now = System.currentTimeMillis()
            val start = now - days * dayMs

            // Son 90 günün oturumlarını topla, güne göre kovala, her günü sakla (EMA korunur)
            val sessions = UsageCollector.collectSessions(this@MainActivity, start, now)
            val buckets = HashMap<String, MutableList<Session>>()
            for (s in sessions) buckets.getOrPut(HistoryStore.dateFor(s.startMs)) { ArrayList() }.add(s)
            for ((d, list) in buckets)
                HistoryStore.upsertDay(this@MainActivity, d, FeatureExtractor.extractDaily(list))

            val json = HistoryStore.historyArray(this@MainActivity, 90).toString()
            runOnUiThread {
                web.evaluateJavascript("window.setFeatureHistory(${JSONObject.quote(json)});", null)
            }
        }.start()
    }

    private fun scheduleDaily() {
        val req = PeriodicWorkRequestBuilder<DailyWorker>(1, TimeUnit.DAYS).build()
        WorkManager.getInstance(this)
            .enqueueUniquePeriodicWork("ayna-daily", ExistingPeriodicWorkPolicy.KEEP, req)
    }

    /** JITAI: her 15 dakikada bir kompulsif örüntü kontrolü (Nahum-Shani vd., 2018). */
    private fun scheduleTrigger() {
        val req = PeriodicWorkRequestBuilder<TriggerWorker>(15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(this)
            .enqueueUniquePeriodicWork("ayna-trigger", ExistingPeriodicWorkPolicy.KEEP, req)
    }

    /** WebView'den çağrılan köprü. */
    inner class Bridge {
        @JavascriptInterface
        fun submitEma(mood: Int, motive: String) {
            HistoryStore.setEma(this@MainActivity, HistoryStore.today(), mood, if (motive == "escape") 1 else 0)
            runOnUiThread { refresh() }
        }
        @JavascriptInterface
        fun wipe() {
            HistoryStore.clear(this@MainActivity)
            runOnUiThread { refresh() }
        }
        @JavascriptInterface
        fun shareText(text: String) {
            runOnUiThread {
                val i = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, text)
                }
                startActivity(Intent.createChooser(i, "Paylaş"))
            }
        }
    }
}