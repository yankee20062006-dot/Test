package it.gm.prezzo

import android.app.*
import android.content.*
import android.net.Uri
import androidx.work.*
import java.net.*
import java.text.SimpleDateFormat
import java.util.*

const val CODE = "TLS-DCS-J3-HM-V2-ASY"
const val SCONTO = 0.05 // avviso se scende di almeno il 5%

data class Store(val name: String, val cur: String, val url: String)

val STORES = listOf(
    Store("WRS (IVA incl.)", "€", "https://www.wrs.it/en/quick-shifter/502228-translogic-quickshifter-sensor-kit-ducati-hypermotard-950-2019-2025.html"),
    Store("Racing-Products", "€", "https://www.racing-products.com/us/quickshifters-blippers/dcs-sensor/"),
    Store("Translogic UK (IVA escl.)", "£", "https://translogicuk.com/oem-quickshifters.php"),
    Store("Translogic USA", "$", "https://translogicusa.com/oem-quickshifters.php")
)

fun number(s: String): Double? {
    val t = s.trimEnd('.', ',')
    val i = maxOf(t.lastIndexOf('.'), t.lastIndexOf(','))
    val dec = i >= 0 && t.length - i - 1 <= 2
    val whole = (if (dec) t.substring(0, i) else t).filter { it.isDigit() }
    return (if (dec) "$whole.${t.substring(i + 1)}" else whole).toDoubleOrNull()
}

fun parse(store: Store, html: String): Double? {
    if (store.url.contains("wrs.it")) {
        val m = Regex("product:price:amount\"\\s+content=\"([0-9.]+)\"").find(html)
        return m?.groupValues?.get(1)?.toDoubleOrNull()
    }
    val text = html.replace(Regex("<[^>]+>"), " ")
        .replace("&euro;", "€").replace("&pound;", "£").replace("&nbsp;", " ")
    val c = Regex.escape(store.cur)
    val price = Regex("$c\\s*(\\d[\\d.,]*)|(\\d[\\d.,]*)\\s*$c")
    for (part in text.split(CODE).drop(1)) {
        // non sconfinare nel prodotto successivo
        val own = part.take(600).substringBefore("TLS-").substringBefore("Translogic Quickshifter sensor")
        val m = price.find(own) ?: continue
        return number(m.groupValues[1].ifEmpty { m.groupValues[2] })
    }
    return null
}

fun download(url: String): String {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 20000
    c.readTimeout = 20000
    c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) Chrome/130 Mobile Safari/537.36")
    return c.inputStream.bufferedReader().use { it.readText() }
}

fun prefs(c: Context): SharedPreferences = c.getSharedPreferences("prezzi", Context.MODE_PRIVATE)

/** Controlla tutti i negozi (da chiamare fuori dal thread principale). */
fun checkAll(ctx: Context) {
    val p = prefs(ctx)
    val day = SimpleDateFormat("dd/MM HH:mm", Locale.ITALY).format(Date())
    STORES.forEachIndexed { i, s ->
        val price = runCatching { parse(s, download(s.url)) }.getOrNull()
        if (price == null) {
            p.edit().putString("err$i", "Non letto il $day").apply()
            return@forEachIndexed
        }
        val ref = p.getFloat("ref$i", price.toFloat()).toDouble() // prezzo più alto visto
        val last = p.getFloat("last$i", price.toFloat()).toDouble()
        val target = p.getString("target", "")?.toDoubleOrNull()
        val offer = price <= ref * (1 - SCONTO) || (s.cur == "€" && target != null && price <= target)
        val notified = p.getFloat("notified$i", Float.MAX_VALUE)
        if (offer && price < notified) notify(ctx, i, s, price, ref)
        val history = (p.getString("hist$i", "")!!.lines().filter { it.isNotEmpty() } +
            if (price != last || !p.contains("last$i")) listOf("$day  ${s.cur}%.2f".format(price)) else emptyList()).takeLast(30)
        p.edit().putFloat("last$i", price.toFloat()).putFloat("ref$i", maxOf(ref, price).toFloat())
            .putFloat("notified$i", if (offer) minOf(notified, price.toFloat()) else Float.MAX_VALUE)
            .putString("hist$i", history.joinToString("\n")).putString("err$i", "Controllato il $day").apply()
    }
}

fun notify(ctx: Context, id: Int, s: Store, price: Double, ref: Double) {
    val nm = ctx.getSystemService(NotificationManager::class.java)
    nm.createNotificationChannel(NotificationChannel("offerte", "Offerte", NotificationManager.IMPORTANCE_HIGH))
    val open = PendingIntent.getActivity(ctx, id, Intent(Intent.ACTION_VIEW, Uri.parse(s.url)), PendingIntent.FLAG_IMMUTABLE)
    nm.notify(id, Notification.Builder(ctx, "offerte")
        .setSmallIcon(android.R.drawable.stat_notify_more)
        .setContentTitle("Quickshifter in offerta: ${s.name}")
        .setContentText("${s.cur}%.2f (riferimento ${s.cur}%.2f)".format(price, ref))
        .setContentIntent(open).setAutoCancel(true).build())
}

class CheckWorker(c: Context, p: WorkerParameters) : Worker(c, p) {
    override fun doWork(): Result { checkAll(applicationContext); return Result.success() }
}

fun schedule(ctx: Context) {
    val req = PeriodicWorkRequestBuilder<CheckWorker>(6, java.util.concurrent.TimeUnit.HOURS)
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
    WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("prezzi", ExistingPeriodicWorkPolicy.KEEP, req)
}
