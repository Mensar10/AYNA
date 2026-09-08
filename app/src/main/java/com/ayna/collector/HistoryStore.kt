package com.ayna.collector

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Günlük özellik geçmişini cihazda kalıcı tutar.
 *
 * Room yerine SharedPreferences + JSON kullanır: aynı işi görür (geçmiş
 * birikir, kullanıcı telefon geçmişini silse bile baz çizgisi bozulmaz),
 * ama ek derleme (annotation processing) gerektirmez. Room'a geçiş ileride
 * kolay bir yükseltmedir.
 *
 * Her gün için 11 alan saklanır (davranış + EMA). EMA (ruh hâli, kaçış)
 * kullanıcı yoklamayı yanıtladığında güncellenir; özellik yeniden
 * hesaplanınca EMA korunur.
 */
object HistoryStore {

    private const val PREF = "ayna_store"
    private const val KEY = "history"
    private val FMT get() = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    private fun prefs(c: Context) = c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
    private fun load(c: Context): JSONObject =
        try { JSONObject(prefs(c).getString(KEY, "{}") ?: "{}") } catch (e: Exception) { JSONObject() }
    private fun save(c: Context, o: JSONObject) = prefs(c).edit().putString(KEY, o.toString()).apply()

    fun today(): String = FMT.format(Date())
    fun dateFor(ms: Long): String = FMT.format(Date(ms))

    /** Günün davranış özelliklerini yazar; o güne ait EMA varsa korur. */
    fun upsertDay(c: Context, date: String, f: DailyFeatures) {
        val o = load(c)
        val existing = o.optJSONObject(date)
        val j = JSONObject()
        j.put("entertainment_share", f.entertainmentShare)
        j.put("long_blocks", f.longBlocks)
        j.put("night_minutes", f.nightMinutes)
        j.put("mean_session", f.meanSession)
        j.put("max_session", f.maxSession)
        j.put("app_entropy", f.appEntropy)
        j.put("immediate_return", f.immediateReturn)
        j.put("launches_per_hour", f.launchesPerHour)
        j.put("comm_share", f.commShare)
        j.put("ema_mood", existing?.optDouble("ema_mood", 3.0) ?: 3.0)
        j.put("ema_escape", existing?.optDouble("ema_escape", 0.0) ?: 0.0)
        o.put(date, j)
        save(c, o)
    }

    /** Kullanıcının yoklama cevabını o güne işler. */
    fun setEma(c: Context, date: String, mood: Int, escape: Int) {
        val o = load(c)
        val j = o.optJSONObject(date) ?: JSONObject()
        j.put("ema_mood", mood.toDouble())
        j.put("ema_escape", escape.toDouble())
        o.put(date, j)
        save(c, o)
    }

    fun clear(c: Context) = prefs(c).edit().remove(KEY).apply()

    /** Son `limit` günü tarih sırasıyla (eski→yeni) JSON dizi olarak döndürür. */
    fun historyArray(c: Context, limit: Int): JSONArray {
        val o = load(c)
        val dates = o.keys().asSequence().toMutableList()
        dates.sort()
        val arr = JSONArray()
        for (d in dates.takeLast(limit)) {
            val j = o.optJSONObject(d) ?: continue
            j.put("date", d)
            arr.put(j)
        }
        return arr
    }
}
