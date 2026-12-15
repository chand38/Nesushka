package ru.nesushka.app

import android.Manifest
import android.app.AlarmManager
import android.app.DatePickerDialog
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.TimePickerDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.google.android.material.snackbar.Snackbar
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.Random
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt

const val APP_VERSION = "1.14"

enum class Kind { FEED, SUPP }
enum class Wx(val key: String, val label: String, val icon: String) {
    SUN("sun", "Солнце", "☀"), CLOUD("cloud", "Облачно", "☁"), RAIN("rain", "Дождь", "🌧"),
    SNOW("snow", "Снег", "❄"), FOG("fog", "Туман", "🌫");
    companion object {
        fun of(k: String?): Wx? = entries.firstOrNull { it.key == k }
        fun byLabel(s: String?): Wx? = entries.firstOrNull { it.label.equals(s?.trim(), true) }
    }
}
data class Cat(val key: String, val name: String, val kind: Kind, val unit: String = "г",
               val norm: Double? = null, val hint: String = "")

val CATALOG = listOf(
    Cat("wheat", "Пшеница", Kind.FEED, norm = 50.0),
    Cat("barley", "Ячмень", Kind.FEED, norm = 30.0),
    Cat("corn", "Кукуруза", Kind.FEED, norm = 30.0),
    Cat("oats", "Овёс", Kind.FEED, norm = 20.0),
    Cat("millet", "Просо", Kind.FEED, norm = 15.0),
    Cat("rye", "Рожь", Kind.FEED, norm = 7.0, hint = "не более 10% рациона"),
    Cat("sorghum", "Сорго", Kind.FEED, norm = 15.0),
    Cat("peas", "Горох", Kind.FEED, norm = 15.0),
    Cat("bran", "Отруби пшеничные", Kind.FEED, norm = 15.0),
    Cat("grain_mix", "Зерносмесь", Kind.FEED, norm = 80.0),
    Cat("pk1", "Комбикорм ПК-1", Kind.FEED, norm = 115.0),
    Cat("pk2", "Комбикорм ПК-2", Kind.FEED, norm = 115.0),
    Cat("pk_nes", "Комбикорм «Несушка»", Kind.FEED, norm = 115.0),
    Cat("sun_meal", "Шрот подсолнечный", Kind.FEED, norm = 8.0),
    Cat("soy_meal", "Шрот соевый", Kind.FEED, norm = 9.0),
    Cat("grass_meal", "Травяная мука", Kind.FEED, norm = 5.0),
    Cat("yeast", "Дрожжи кормовые", Kind.FEED, norm = 4.0),
    Cat("greens", "Зелень / трава", Kind.FEED, norm = 35.0),
    Cat("wet_mash", "Мешанка влажная", Kind.FEED, norm = 120.0),
    Cat("potato", "Картофель варёный", Kind.FEED, norm = 40.0),
    Cat("carrot", "Морковь / тыква", Kind.FEED, norm = 30.0),
    Cat("chalk", "Мел кормовой", Kind.SUPP, norm = 4.5),
    Cat("shell", "Ракушка", Kind.SUPP, norm = 6.0),
    Cat("limestone", "Известняковая крошка", Kind.SUPP, norm = 4.5),
    Cat("bone_meal", "Костная мука", Kind.SUPP, norm = 2.5),
    Cat("fish_meal", "Рыбная мука", Kind.SUPP, norm = 4.0),
    Cat("sulfur", "Сера кормовая", Kind.SUPP, norm = 0.7),
    Cat("salt", "Соль поваренная", Kind.SUPP, norm = 0.4),
    Cat("grit", "Гравий / гастролиты", Kind.SUPP, norm = 4.0),
    Cat("charcoal", "Древесный уголь", Kind.SUPP, norm = 1.5),
    Cat("vitamins", "Витамины (комплекс)", Kind.SUPP),
    Cat("ad3e", "Витамин AD3E", Kind.SUPP, "мл"),
    Cat("chiktonik", "Чиктоник", Kind.SUPP, "мл", 0.2),
    Cat("aminovital", "Аминовитал", Kind.SUPP, "мл"),
    Cat("ryabushka", "Премикс «Рябушка»", Kind.SUPP, norm = 1.0),
    Cat("felucen", "Премикс «Фелуцен»", Kind.SUPP, norm = 1.5),
    Cat("zolushka", "Премикс «Золушка»", Kind.SUPP, norm = 1.0),
    Cat("solnyshko", "Премикс «Солнышко»", Kind.SUPP, norm = 1.0)
)
fun cat(key: String) = CATALOG.firstOrNull { it.key == key }

data class Item(val key: String, val name: String, val amount: Double, val unit: String = "г") {
    fun json() = JSONArray().apply { put(key); put(name); put(amount); put(unit) }
    companion object { fun from(a: JSONArray) = Item(a.getString(0), a.getString(1), a.getDouble(2), a.optString(3, "г")) }
}
data class Ration(val since: String, val title: String, val feeds: List<Item>, val supps: List<Item>) {
    fun json() = JSONObject().apply {
        put("since", since); put("title", title)
        put("feeds", JSONArray().also { a -> feeds.forEach { a.put(it.json()) } })
        put("supps", JSONArray().also { a -> supps.forEach { a.put(it.json()) } })
    }
    companion object { fun from(o: JSONObject): Ration {
        fun items(n: String): List<Item> { val a = o.optJSONArray(n) ?: JSONArray(); return (0 until a.length()).map { Item.from(a.getJSONArray(it)) } }
        return Ration(o.getString("since"), o.optString("title", "Рацион"), items("feeds"), items("supps"))
    } }
}
data class Rec(val date: String, val eggs: Int, val hens: Int, val feeds: List<Item>, val supps: List<Item>,
               val temp: Double?, val weather: String?, val note: String, val pressure: Double? = null) {
    val feedG get() = feeds.sumOf { it.amount }
    fun json() = JSONObject().apply {
        put("date", date); put("eggs", eggs); put("hens", hens)
        put("feeds", JSONArray().also { a -> feeds.forEach { a.put(it.json()) } })
        put("supps", JSONArray().also { a -> supps.forEach { a.put(it.json()) } })
        put("temp", temp ?: JSONObject.NULL); put("weather", weather ?: JSONObject.NULL)
        put("note", note); put("pressure", pressure ?: JSONObject.NULL)
    }
    companion object { fun from(o: JSONObject): Rec {
        fun items(n: String): List<Item> { val a = o.optJSONArray(n) ?: JSONArray(); return (0 until a.length()).map { Item.from(a.getJSONArray(it)) } }
        var w = o.optString("weather", "").ifBlank { null }
        if (w != null && Wx.of(w) == null) w = Wx.byLabel(w)?.key
        return Rec(o.getString("date"), o.getInt("eggs"), o.optInt("hens", 120), items("feeds"), items("supps"),
            if (o.isNull("temp")) null else o.getDouble("temp"), w, o.optString("note", ""),
            if (o.isNull("pressure")) null else o.getDouble("pressure"))
    } }
}

val RU = Locale("ru")
fun today(): LocalDate = LocalDate.now()
fun iso(d: LocalDate) = d.toString()
fun pd(s: String) = LocalDate.parse(s)
fun days(a: LocalDate, b: LocalDate) = ChronoUnit.DAYS.between(a, b).toInt()
fun fmtDay(d: LocalDate) = DateTimeFormatter.ofPattern("d MMMM", RU).format(d)
fun fmtShort(d: LocalDate) = DateTimeFormatter.ofPattern("d MMM", RU).format(d)
fun fmtFull(d: LocalDate) = DateTimeFormatter.ofPattern("d MMMM yyyy", RU).format(d)
fun fmtMonth(d: LocalDate) = DateTimeFormatter.ofPattern("LLLL yyyy", RU).format(d).replaceFirstChar { it.uppercase(RU) }
fun wd(d: LocalDate) = DateTimeFormatter.ofPattern("EEE", RU).format(d)
fun n1(v: Double) = String.format(RU, "%.1f", v)
fun n0(v: Double) = String.format(RU, "%,.0f", v).replace(',', ' ')
fun plural(n: Int, a: String, b: String, c: String): String { val x = abs(n) % 100; val y = x % 10
    return when { x in 11..14 -> c; y == 1 -> a; y in 2..4 -> b; else -> c } }
fun eggsW(n: Int) = plural(n, "яйцо", "яйца", "яиц")
fun daysW(n: Int) = plural(n, "день", "дня", "дней")
fun presWord(p: Double): String = when { p < 750 -> "пониженное"; p > 770 -> "повышенное"; else -> "нормальное" }

const val SYNODIC = 29.530588853
val MOON_ICONS = listOf("🌑", "🌒", "🌓", "🌔", "🌕", "🌖", "🌗", "🌘")
val MOON_PHASES = listOf("Новолуние", "Растущий серп", "Первая четверть", "Растущая Луна",
    "Полнолуние", "Убывающая Луна", "Последняя четверть", "Убывающий серп")
fun moonAge(d: LocalDate): Double {
    val epoch = LocalDate.of(2000, 1, 6).toEpochDay().toDouble()
    var age = (d.toEpochDay().toDouble() - epoch) % SYNODIC
    if (age < 0) age += SYNODIC
    return age
}
fun moonDay(d: LocalDate) = moonAge(d).toInt() + 1
fun moonPhase(d: LocalDate) = (((moonAge(d) + SYNODIC / 16) / (SYNODIC / 8)).toInt()) % 8
fun moonLabel(d: LocalDate) = "${MOON_ICONS[moonPhase(d)]} ${MOON_PHASES[moonPhase(d)]}"

object C {
    var BG = 0xFF160F08.toInt(); var SUR = 0xFF241A0E.toInt(); var SUR2 = 0xFF2E2012.toInt()
    var LINE = 0xFF3E2C17.toInt(); var CREAM = 0xFFF5EAD6.toInt(); var CREAM2 = 0xFFCDB697.toInt()
    var MUT = 0xFF9B8465.toInt(); var YOLK = 0xFFFFB02E.toInt(); var YOLK2 = 0xFFFFCF6A.toInt()
    var COMB = 0xFFFF5C40.toInt(); var LEAF = 0xFF93D44F.toInt(); var SKY = 0xFF5FC9F2.toInt()
    var BERRY = 0xFFEF7FC0.toInt(); var INK = 0xFF2B1600.toInt()
}

class SlowScrollView(c: Context) : ScrollView(c) {
    var inertia = false
    override fun fling(velocityY: Int) { if (inertia) super.fling(velocityY) }
}

object Store {
    lateinit var ctx: Context
    val records = LinkedHashMap<String, Rec>()
    val wxCache = HashMap<String, Triple<Double?, String?, Double?>>()
    var ration = Ration(iso(today()), "Базовый", emptyList(), emptyList())
    var hens = 120
    var reminderOn = true; var reminderTime = "19:00"; var lastReminded = ""
    var autoWx = true; var lat: Double? = null; var lon: Double? = null; var place = ""
    private val io = Executors.newSingleThreadExecutor()
    private val file get() = File(ctx.filesDir, "nesushka.json")

    fun init(c: Context) { if (::ctx.isInitialized) return; ctx = c.applicationContext; load() }

    private fun load() {
        runCatching {
            if (file.exists()) {
                val o = JSONObject(file.readText())
                hens = o.optInt("hens", 120); reminderOn = o.optBoolean("reminderOn", true)
                reminderTime = o.optString("reminderTime", "19:00"); lastReminded = o.optString("lastReminded", "")
                autoWx = o.optBoolean("autoWx", true)
                lat = if (o.isNull("lat")) null else o.optDouble("lat"); lon = if (o.isNull("lon")) null else o.optDouble("lon")
                place = o.optString("place", "")
                o.optJSONObject("ration")?.let { ration = Ration.from(it) }
                val a = o.optJSONArray("records") ?: JSONArray()
                for (i in 0 until a.length()) { val r = Rec.from(a.getJSONObject(i)); records[r.date] = r }
                val wc = o.optJSONObject("wx")
                if (wc != null) { val ks = wc.keys(); while (ks.hasNext()) { val k = ks.next(); val v = wc.getJSONObject(k)
                    wxCache[k] = Triple(if (v.isNull("t")) null else v.getDouble("t"), if (v.isNull("w")) null else v.getString("w"), if (v.isNull("p")) null else v.getDouble("p")) } }
            } else { seed(); save() }
        }.onFailure { seed() }
        if (ration.feeds.isEmpty()) ration = defaultRation(hens)
    }
    fun save() {
        val o = JSONObject().apply {
            put("hens", hens); put("reminderOn", reminderOn); put("reminderTime", reminderTime)
            put("lastReminded", lastReminded); put("autoWx", autoWx)
            put("lat", lat ?: JSONObject.NULL); put("lon", lon ?: JSONObject.NULL); put("place", place)
            put("ration", ration.json())
            put("wx", JSONObject().also { w -> wxCache.forEach { (k, v) -> w.put(k, JSONObject().apply {
                put("t", v.first ?: JSONObject.NULL); put("w", v.second ?: JSONObject.NULL); put("p", v.third ?: JSONObject.NULL) }) } })
            put("records", JSONArray().also { a -> records.values.sortedBy { it.date }.forEach { a.put(it.json()) } })
        }
        val s = o.toString(); io.execute { runCatching { file.writeText(s) } }
    }
    fun putWx(date: String, t: Double?, w: String?, p: Double?) {
        wxCache[date] = Triple(t, w, p)
        records[date]?.let { records[date] = it.copy(temp = t ?: it.temp, weather = w ?: it.weather, pressure = p ?: it.pressure) }
        save()
    }
    fun putWxMany(list: List<Pair<String, Triple<Double?, String?, Double?>>>) {
        list.forEach { (date, v) ->
            wxCache[date] = v
            records[date]?.let { records[date] = it.copy(temp = v.first ?: it.temp, weather = v.second ?: it.weather, pressure = v.third ?: it.pressure) }
        }
        save()
    }
    fun firstDate(): LocalDate = records.keys.minOrNull()?.let { pd(it) } ?: today().minusDays(29)
    fun defaultRation(h: Int): Ration {
        fun it(k: String, ph: Double) = cat(k)!!.let { Item(it.key, it.name, ph * h, it.unit) }
        return Ration(iso(today()), "Базовый",
            listOf(it("wheat", 42.0), it("barley", 25.0), it("corn", 25.0), it("pk1", 29.0)),
            listOf(it("chalk", 5.5), it("shell", 6.0), it("bone_meal", 2.0), it("fish_meal", 2.5), it("sulfur", 0.5), it("salt", 0.4), it("ryabushka", 1.0)))
    }
    fun seed() {
        records.clear(); hens = 120
        val r = Random(7); val t = today(); var d = LocalDate.of(t.year, 1, 1)
        ration = defaultRation(hens)
        while (d.isBefore(t)) {
            if (days(d, t) > 8 && r.nextDouble() < 0.03) { d = d.plusDays(1); continue }
            val doy = d.dayOfYear
            val base = 57.5 + 40 * exp(-((doy - 170.0) * (doy - 170.0)) / 7688.0)
            var e = (base + (r.nextDouble() * 2 - 1) * 2.2).roundToInt()
            if (r.nextDouble() < 0.014) e += 7 + r.nextInt(6)
            e = e.coerceIn(38, 128)
            val temp = ((11.5 - 8 * exp(-((doy - 20.0) * (doy - 20.0)) / 2600.0) + (r.nextDouble() * 2 - 1) * 3) * 10).roundToInt() / 10.0
            val pres = (735 + r.nextDouble() * 50).roundToInt().toDouble()
            val wx = if (temp < 0.5) Wx.SNOW else if (temp < 8) Wx.CLOUD else Wx.SUN
            fun jit(l: List<Item>) = l.map { it.copy(amount = (it.amount * (0.97 + r.nextDouble() * 0.06) * 100).roundToInt() / 100.0) }
            records[iso(d)] = Rec(iso(d), e, hens, jit(ration.feeds), jit(ration.supps), temp, wx.key, "", pres)
            d = d.plusDays(1)
        }
    }
    fun on(a: LocalDate, b: LocalDate) = records.values.filter { it.date >= iso(a) && it.date <= iso(b) }.sortedBy { it.date }
    fun streak(): Int { var d = if (records.containsKey(iso(today()))) today() else today().minusDays(1); var s = 0
        while (records.containsKey(iso(d))) { s++; d = d.minusDays(1) }; return s }

    fun importCsv(text: String, replace: Boolean): Int {
        val rows = parseCsv(text)
        if (rows.size < 2) return 0
        val head = rows[0].map { it.trim().lowercase(RU) }
        if (head.size >= 3 && head[0] == "месяц") {
            val months = mapOf("январь" to 1, "февраль" to 2, "март" to 3, "апрель" to 4, "май" to 5, "июнь" to 6,
                "июль" to 7, "август" to 8, "сентябрь" to 9, "октябрь" to 10, "ноябрь" to 11, "декабрь" to 12)
            val year = today().year
            val parsed = mutableListOf<Rec>()
            rows.drop(1).forEach { r ->
                if (r.size >= 3) {
                    val m = months[r[0].trim().lowercase(RU)]
                    val d = r[1].trim().toIntOrNull()
                    val e = r[2].trim().toIntOrNull()
                    if (m != null && d != null && d in 1..31 && e != null && e in 0..999) {
                        runCatching {
                            val dt = LocalDate.of(year, m, d)
                            if (!dt.isAfter(today())) parsed.add(Rec(iso(dt), e, hens, emptyList(), emptyList(), null, null, ""))
                        }
                    }
                }
            }
            if (parsed.isEmpty()) return 0
            if (replace) records.clear()
            parsed.forEach { records[it.date] = it }
            save(); return parsed.size
        }
        fun ix(vararg n: String): Int { n.forEach { val i = head.indexOf(it); if (i >= 0) return i }; return -1 }
        val iD = ix("date", "дата"); val iE = ix("eggs", "яйца")
        if (iD < 0 || iE < 0) return 0
        val iT = ix("temp_c", "температура"); val iW = ix("weather", "погода")
        val iN = ix("note", "заметка"); val iH = ix("hens", "голов"); val iF = ix("feed_g", "корм")
        val parsed = rows.drop(1).mapNotNull { r ->
            fun c(i: Int) = if (i in r.indices) r[i] else ""
            Rec.from(JSONObject().apply {
                put("date", c(iD).trim())
                put("eggs", c(iE).trim().toIntOrNull() ?: -1)
                put("temp", c(iT).trim().replace(',', '.').toDoubleOrNull() ?: JSONObject.NULL)
                put("weather", c(iW)); put("note", c(iN))
                put("hens", c(iH).trim().toIntOrNull() ?: JSONObject.NULL)
                val g = c(iF).trim().replace(',', '.').toDoubleOrNull()
                put("feeds", if (g != null && g > 0) JSONArray().put(Item("grain_mix", "Зерносмесь", g).json()) else JSONArray())
            })
        }
        if (parsed.isEmpty()) return 0
        if (replace) records.clear()
        parsed.forEach { records[it.date] = it }
        save(); return parsed.size
    }
    fun importJson(text: String, replace: Boolean): Int {
        val root = JSONObject(text)
        val arr = root.optJSONArray("records") ?: JSONArray()
        val parsed = (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(Rec::from) }
        if (parsed.isEmpty()) return 0
        if (replace) records.clear()
        parsed.forEach { records[it.date] = it }
        save(); return parsed.size
    }
}

fun parseCsv(input: String): List<List<String>> {
    val text = input.removePrefix("\uFEFF")
    val rows = mutableListOf<List<String>>()
    var row = mutableListOf<String>(); val cur = StringBuilder(); var inQ = false; var i = 0
    while (i < text.length) {
        val c = text[i]
        when {
            inQ -> when {
                c == '"' && i + 1 < text.length && text[i + 1] == '"' -> { cur.append('"'); i++ }
                c == '"' -> inQ = false
                else -> cur.append(c)
            }
            c == '"' -> inQ = true
            c == ',' || c == ';' -> { row.add(cur.toString()); cur.setLength(0) }
            c == '\n' || c == '\r' -> {
                if (c == '\r' && i + 1 < text.length && text[i + 1] == '\n') i++
                row.add(cur.toString()); cur.setLength(0)
                if (row.any { it.isNotBlank() }) rows.add(row); row = mutableListOf()
            }
            else -> cur.append(c)
        }
        i++
    }
    row.add(cur.toString()); if (row.any { it.isNotBlank() }) rows.add(row)
    return rows
}

class ChartView(c: Context) : View(c) {
    var values: List<Double?> = emptyList(); var labels: List<String> = emptyList()
    var pressure: List<Double?> = emptyList(); var moon: List<Double?> = emptyList()
    var phases: List<Int> = emptyList()
    var showPres = false; var showMoon = false
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat(); val h = height.toFloat(); val pad = 34f
        if (values.isEmpty()) return
        val mx = max(10.0, values.filterNotNull().maxOrNull() ?: 10.0) + 4
        val step = (w - pad - 8) / max(1, values.size - 1)
        p.style = Paint.Style.FILL
        p.color = C.LINE; p.strokeWidth = 1f
        for (i in 0..4) { val y = pad + (h - pad * 2) * i / 4; canvas.drawLine(pad, y, w - 8, y, p)
            p.color = C.MUT; p.textSize = 20f; canvas.drawText(((mx * (4 - i) / 4)).roundToInt().toString(), 2f, y + 6, p); p.color = C.LINE }
        if (showPres) {
            val ps = pressure.filterNotNull()
            if (ps.isNotEmpty()) {
                val pmin = ps.min(); val pmax = ps.max(); val pr = if (pmax > pmin) pmax - pmin else 1.0
                p.color = C.SKY; p.strokeWidth = 3f; p.style = Paint.Style.STROKE
                var lx = -1f; var ly = -1f
                pressure.forEachIndexed { i, v -> if (v != null) { val x = pad + i * step; val y = pad + (h - pad * 2) * (1 - (v - pmin) / pr).toFloat()
                    if (lx >= 0) canvas.drawLine(lx, ly, x, y, p); lx = x; ly = y } else lx = -1f }
                p.style = Paint.Style.FILL; p.textSize = 18f; p.color = C.SKY
                val t1 = "${n0(pmax)} мм"; val t2 = "${n0(pmin)} мм"
                canvas.drawText(t1, w - 8 - p.measureText(t1), pad + 14, p)
                canvas.drawText(t2, w - 8 - p.measureText(t2), h - pad - 4, p)
            }
        }
        if (showMoon) {
            p.color = C.BERRY; p.strokeWidth = 3f; p.style = Paint.Style.STROKE
            var lx = -1f; var ly = -1f
            moon.forEachIndexed { i, v -> if (v != null) { val x = pad + i * step; val y = pad + (h - pad * 2) * (1 - (v - 1) / 29).toFloat()
                if (lx >= 0) canvas.drawLine(lx, ly, x, y, p); lx = x; ly = y } else lx = -1f }
            p.style = Paint.Style.FILL; p.textSize = 24f
            phases.forEachIndexed { i, ph ->
                if (ph % 2 == 0 && (i == 0 || phases[i - 1] != ph)) {
                    val x = pad + i * step
                    p.color = C.BERRY; p.strokeWidth = 1f; p.style = Paint.Style.STROKE
                    canvas.drawLine(x, pad, x, h - pad, p)
                    p.style = Paint.Style.FILL
                    canvas.drawText(MOON_ICONS[ph], x - 12, pad + 22, p)
                }
            }
        }
        p.color = C.YOLK; p.strokeWidth = 4f; p.style = Paint.Style.STROKE
        var px = -1f; var py = -1f
        values.forEachIndexed { i, v -> if (v != null) { val x = pad + i * step; val y = pad + (h - pad * 2) * (1 - v / mx).toFloat()
            if (px >= 0) canvas.drawLine(px, py, x, y, p); px = x; py = y } else { px = -1f } }
        p.style = Paint.Style.FILL
        values.forEachIndexed { i, v -> if (v != null) { val x = pad + i * step; val y = pad + (h - pad * 2) * (1 - v / mx).toFloat()
            p.color = C.SUR; canvas.drawCircle(x, y, 6f, p); p.color = C.YOLK; canvas.drawCircle(x, y, 4f, p) } }
        p.color = C.MUT; p.textSize = 18f
        val every = max(1, values.size / 5)
        labels.forEachIndexed { i, s -> if (i % every == 0) canvas.drawText(s, pad + i * step - 14, h - 6, p) }
    }
}

class MainActivity : AppCompatActivity() {
    private lateinit var content: LinearLayout
    private lateinit var scroll: ScrollView
    private var tab = 0
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private var lastDeleted: List<Rec> = emptyList()
    private var pendingCsv = ""
    private var pendingReplace = false
    private var rFrom = today().minusDays(29); private var rTo = today()
    private var chPres = false; private var chMoon = false
    private var jFrom = today().minusDays(29); private var jTo = today()
    private var jLabel = "30 дней"; private var jLimit = 150
    private var jq = ""; private var jsort = 0
    private var searchRunnable: Runnable? = null

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val night = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
        if (!night) { C.BG=0xFFF4ECDD.toInt(); C.SUR=0xFFFBF6EA.toInt(); C.SUR2=0xFFF1E7D2.toInt(); C.LINE=0xFFD9C9A8.toInt(); C.CREAM=0xFF3A2A12.toInt(); C.CREAM2=0xFF6B5636.toInt(); C.MUT=0xFF8A7452.toInt(); C.YOLK=0xFFE08900.toInt(); C.YOLK2=0xFFB46A00.toInt(); C.COMB=0xFFD64524.toInt(); C.LEAF=0xFF5A8F2A.toInt(); C.SKY=0xFF1F7FA8.toInt(); C.BERRY=0xFFB03A80.toInt(); C.INK=0xFFFFFFFF.toInt() }
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = !night
        Store.init(this)
        jFrom = Store.firstDate(); jTo = today(); jLabel = "Всё время"
        window.statusBarColor = C.BG; window.navigationBarColor = C.BG
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(C.BG) }
        val sbh = runCatching { resources.getDimensionPixelSize(resources.getIdentifier("status_bar_height", "dimen", "android")) }.getOrDefault(0)
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(dp(16), sbh + dp(10), dp(16), dp(10)); gravity = Gravity.CENTER_VERTICAL }
        head.addView(TextView(this).apply { text = "🥚 Несушка"; setTextColor(C.CREAM); textSize = 20f; setTypeface(typeface, android.graphics.Typeface.BOLD) })
        head.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        head.addView(TextView(this).apply { text = "v$APP_VERSION · ${Store.hens} гол."; setTextColor(C.MUT); textSize = 13f })
        root.addView(head)
        scroll = SlowScrollView(this).apply { layoutParams = LinearLayout.LayoutParams(-1, 0, 1f); isFillViewport = true }
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, dp(14), dp(14)) }
        scroll.addView(content); root.addView(scroll)
        val navh = runCatching { resources.getDimensionPixelSize(resources.getIdentifier("navigation_bar_height", "dimen", "android")) }.getOrDefault(0)
        val nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setBackgroundColor(C.SUR); setPadding(0, 0, 0, navh) }
        listOf("Сегодня", "Журнал", "Рацион", "Отчёты", "Ещё").forEachIndexed { i, t ->
            nav.addView(Button(this).apply { text = t; textSize = 11f; setTextColor(if (i == tab) C.YOLK2 else C.MUT)
                setBackgroundColor(Color.TRANSPARENT); layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
                setOnClickListener { tab = i; show(0); refreshNav(nav) } })
        }
        root.addView(nav)
        var downX = 0f; var downY = 0f; var horiz = false
        scroll.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> { downX = ev.x; downY = ev.y; horiz = false; false }
                android.view.MotionEvent.ACTION_MOVE -> {
                    val dx = ev.x - downX; val dy = ev.y - downY
                    if (!horiz && abs(dx) > dp(18) && abs(dx) > abs(dy)) horiz = true
                    horiz
                }
                android.view.MotionEvent.ACTION_UP -> {
                    val dx = ev.x - downX; val dy = ev.y - downY
                    if (horiz && abs(dx) > dp(60) && abs(dx) > abs(dy)) {
                        if (dx < 0) { tab = (tab + 1) % 5; show(1); refreshNav(nav) }
                        else if (tab == 0) moveTaskToBack(true)
                        else { tab = tab - 1; show(-1); refreshNav(nav) }
                    }
                    horiz = false; false
                }
                else -> false
            }
        }
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (tab != 0) { tab = 0; show(-1); refreshNav(nav) } else { moveTaskToBack(true) }
            }
        })
        setContentView(root)
        show(0)
        Notify.channel(this); Reminder.schedule(this)
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 11)
    }
    private fun refreshNav(nav: LinearLayout) { for (i in 0 until nav.childCount) (nav.getChildAt(i) as Button).setTextColor(if (i == tab) C.YOLK2 else C.MUT) }
    private fun show(dir: Int) {
        content.removeAllViews()
        when (tab) { 0 -> screenToday(); 1 -> journal(); 2 -> ration(); 3 -> reports(); else -> settings() }
        scroll.scrollTo(0, 0)
        (scroll as SlowScrollView).inertia = (tab == 1)
        content.animate().cancel()
        if (dir != 0 && scroll.width > 0) {
            content.translationX = (if (dir > 0) scroll.width else -scroll.width).toFloat()
            content.alpha = 0.35f
            content.animate().translationX(0f).alpha(1f).setDuration(200).start()
        } else { content.translationX = 0f; content.alpha = 1f }
    }

    fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    fun card(): LinearLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply { setColor(C.SUR); cornerRadius = dp(16).toFloat(); setStroke(1, C.LINE) }
        setPadding(dp(16), dp(16), dp(16), dp(16))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) } }
    fun txt(s: String, size: Float = 14f, color: Int = C.CREAM, bold: Boolean = false) = TextView(this).apply { text = s; textSize = size; setTextColor(color); if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD) }
    fun btn(s: String, fill: Boolean = false, click: () -> Unit) = Button(this).apply { text = s; textSize = 13f
        setTextColor(if (fill) C.INK else C.CREAM2)
        background = GradientDrawable().apply { cornerRadius = dp(12).toFloat(); if (fill) setColor(C.YOLK) else { setColor(C.SUR2); setStroke(1, C.LINE) } }
        setPadding(dp(14), dp(12), dp(14), dp(12)); setOnClickListener { click() } }
    fun field(hint: String, num: Boolean = false, value: String = "") = EditText(this).apply { this.hint = hint; setText(value)
        setTextColor(C.CREAM); setHintTextColor(C.MUT); textSize = 15f
        if (num) inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        background = GradientDrawable().apply { setColor(C.BG); cornerRadius = dp(10).toFloat(); setStroke(1, C.LINE) }
        setPadding(dp(12), dp(12), dp(12), dp(12)) }
    fun row(vararg v: View): LinearLayout = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        val eq = v.isNotEmpty() && v.all { it is Button || it is EditText }
        v.forEach { addView(it); if (eq) it.layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(3); marginEnd = dp(3) } } }
    fun wide(b: Button): Button { b.layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) }; return b }
    fun gap(h: Int = 8) = View(this).apply { layoutParams = LinearLayout.LayoutParams(1, dp(h)) }
    private fun pickDate(initial: LocalDate, onPick: (LocalDate) -> Unit) {
        DatePickerDialog(this, { _, y, m, d -> onPick(LocalDate.of(y, m + 1, d)) },
            initial.year, initial.monthValue - 1, initial.dayOfMonth).show()
    }

    private fun screenToday() {
        val t = today(); val rec = Store.records[iso(t)]; val cache = Store.wxCache[iso(t)]
        val initTemp = rec?.temp ?: cache?.first
        val initWx = rec?.weather ?: cache?.second
        val initPres = rec?.pressure ?: cache?.third
        content.addView(txt("Сегодня, ${fmtDay(t)}", 22f, C.CREAM, true))
        content.addView(txt("${wd(t)} · ${Store.hens} ${plural(Store.hens, "голова", "головы", "голов")}", 13f, C.MUT))
        content.addView(txt("${moonLabel(t)} · ${moonDay(t)}-е лунные сутки", 13f, C.BERRY))
        content.addView(gap(12))
        val c = card()
        c.addView(txt(if (rec == null) "Сколько яиц сегодня?" else "Сбор записан", 16f, C.CREAM, true))
        c.addView(gap())
        val eggs = field("Яиц", true, (rec?.eggs ?: 0).toString())
        eggs.textSize = 34f; eggs.gravity = Gravity.CENTER
        c.addView(eggs)
        c.addView(gap())
        c.addView(row(
            btn("−10") { eggs.setText(max(0, (eggs.text.toString().toIntOrNull() ?: 0) - 10).toString()) },
            btn("−1") { eggs.setText(max(0, (eggs.text.toString().toIntOrNull() ?: 0) - 1).toString()) },
            btn("+1") { eggs.setText(((eggs.text.toString().toIntOrNull() ?: 0) + 1).coerceAtMost(999).toString()) },
            btn("+10") { eggs.setText(((eggs.text.toString().toIntOrNull() ?: 0) + 10).coerceAtMost(999).toString()) }))
        c.addView(gap())
        val y = Store.records[iso(t.minusDays(1))]
        if (y != null) c.addView(wide(btn("Как вчера · ${y.eggs}") { eggs.setText(y.eggs.toString()) }))
        c.addView(gap())
        val temp = field("°C", true, initTemp?.let { n1(it) } ?: "")
        val pres = field("мм рт. ст.", true, initPres?.let { n0(it) } ?: "")
        val wx = Spinner(this).apply { adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, listOf("—") + Wx.entries.map { "${it.icon} ${it.label}" })
            setSelection(initWx?.let { Wx.of(it)?.ordinal?.plus(1) } ?: 0) }
        c.addView(row(temp, pres))
        c.addView(gap())
        c.addView(wx)
        c.addView(gap())
        val presLbl = txt(initPres?.let { "${n0(it)} мм рт. ст. — ${presWord(it)}" } ?: "", 12f, C.SKY)
        c.addView(presLbl)
        c.addView(gap())
        c.addView(wide(btn("🌤 Подтянуть погоду") { fetchWx(t) { v, w, p ->
            temp.setText(v?.let { n1(it) } ?: "")
            if (w != null) wx.setSelection(w.ordinal + 1)
            pres.setText(p?.let { n0(it) } ?: "")
            presLbl.text = p?.let { "${n0(it)} мм рт. ст. — ${presWord(it)}" } ?: ""
        } }))
        c.addView(gap())
        val note = field("Заметка", value = rec?.note ?: "")
        c.addView(note)
        c.addView(gap())
        c.addView(wide(btn(if (rec == null) "✅ Записать сбор" else "💾 Сохранить изменения", true) {
            val e = eggs.text.toString().toIntOrNull() ?: 0
            val r = Store.ration
            Store.records[iso(t)] = Rec(iso(t), e.coerceIn(0, 999), rec?.hens ?: Store.hens,
                rec?.feeds ?: r.feeds, rec?.supps ?: r.supps,
                temp.text.toString().replace(',', '.').toDoubleOrNull() ?: initTemp,
                if (wx.selectedItemPosition > 0) Wx.entries[wx.selectedItemPosition - 1].key else initWx,
                note.text.toString(),
                pres.text.toString().replace(',', '.').toDoubleOrNull() ?: initPres)
            Store.save(); beep(); toast("Сохранено: $e ${eggsW(e)}"); show(0)
        }))
        content.addView(c)
        val rc = card()
        rc.addView(txt("Рацион подставлен сам · с ${fmtDay(pd(Store.ration.since))}", 14f, C.LEAF, true))
        rc.addView(txt("Корма: ${n1((rec?.feeds ?: Store.ration.feeds).sumOf { it.amount } / 1000)} кг · добавок: ${(rec?.supps ?: Store.ration.supps).size}", 13f, C.CREAM2))
        rc.addView(gap()); rc.addView(wide(btn("Изменить рацион") { tab = 2; show(0) }))
        content.addView(rc)
        val week = Store.on(t.minusDays(6), t); val wt = week.sumOf { it.eggs }
        val sc = card(); sc.addView(row(
            stat("Серия", Store.streak().toString()), stat("За 7 дн", wt.toString()),
            stat("Среднее", if (week.isNotEmpty()) n1(wt.toDouble() / week.size) else "—")))
        content.addView(sc)
        val ch = ChartView(this).apply { layoutParams = LinearLayout.LayoutParams(-1, dp(140))
            val last = (0..13).map { Store.records[iso(t.minusDays((13 - it).toLong()))] }
            values = last.map { it?.eggs?.toDouble() }; labels = last.map { if (it != null) fmtDay(pd(it.date)).substringBefore(' ') else "" } }
        val cc = card(); cc.addView(txt("Последние 14 дней", 13f, C.MUT)); cc.addView(ch); content.addView(cc)
        if (Store.autoWx && Store.lat != null && initTemp == null) fetchWx(t) { v, w, p ->
            temp.setText(v?.let { n1(it) } ?: "")
            if (w != null) wx.setSelection(w.ordinal + 1)
            pres.setText(p?.let { n0(it) } ?: "")
            presLbl.text = p?.let { "${n0(it)} мм рт. ст. — ${presWord(it)}" } ?: ""
        }
    }
    private fun stat(l: String, v: String) = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        addView(txt(v, 22f, C.YOLK2, true)); addView(txt(l, 11f, C.MUT)) }

    private fun setJournal(from: LocalDate, to: LocalDate, label: String) {
        jFrom = from; jTo = to; jLabel = label; jLimit = 150; show(0)
    }
    private fun journal() {
        val t = today()
        content.addView(txt("Журнал", 22f, C.CREAM, true))
        content.addView(txt("Любой период · правка любой записи", 13f, C.MUT))
        content.addView(gap(10))
        content.addView(row(
            btn("7") { setJournal(t.minusDays(6), t, "7 дней") },
            btn("30") { setJournal(t.minusDays(29), t, "30 дней") },
            btn("90") { setJournal(t.minusDays(89), t, "90 дней") },
            btn("Год") { setJournal(LocalDate.of(t.year, 1, 1), t, "Этот год") },
            btn("Всё") { setJournal(Store.firstDate(), t, "Всё время") }))
        content.addView(row(
            btn("📅 Месяц…") { openMonthPicker(true) },
            btn("📆 Дата…") { pickDate(jTo) { d -> setJournal(d, d, fmtFull(d)) } }))
        content.addView(row(
            btn("С: ${fmtShort(jFrom)}") { pickDate(jFrom) { d -> jFrom = d; if (jFrom.isAfter(jTo)) jTo = jFrom; jLabel = "Свой период"; jLimit = 150; show(0) } },
            btn("По: ${fmtShort(jTo)}") { pickDate(jTo) { d -> jTo = d; if (jTo.isBefore(jFrom)) jFrom = jTo; jLabel = "Свой период"; jLimit = 150; show(0) } }))
        content.addView(gap(10))
        val s = field("Поиск: дата, корм, заметка"); s.setText(jq)
        s.addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(e: android.text.Editable?) {
                jq = e.toString()
                searchRunnable?.let { main.removeCallbacks(it) }
                val r = Runnable { rebuildJournal() }
                searchRunnable = r; main.postDelayed(r, 250)
            }
            override fun beforeTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
            override fun onTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
        })
        content.addView(s); content.addView(gap())
        val sp = Spinner(this).apply { adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, listOf("Сначала новые", "Сначала старые", "Больше яиц", "Меньше яиц")); setSelection(jsort)
            onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener { override fun onItemSelected(a: android.widget.AdapterView<*>?, v: View?, p: Int, i: Long) { jsort = p; rebuildJournal() } override fun onNothingSelected(a: android.widget.AdapterView<*>?) {} } }
        content.addView(sp); content.addView(gap())
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; tag = "jlist" }
        content.addView(list); rebuildJournal()
    }
    private fun rebuildJournal() {
        val list = content.findViewWithTag<LinearLayout>("jlist") ?: return; list.removeAllViews()
        var recs = Store.on(jFrom, jTo)
        if (jq.isNotBlank()) recs = recs.filter { it.date.contains(jq) || it.note.contains(jq, true) || it.eggs.toString() == jq || it.feeds.any { f -> f.name.contains(jq, true) } }
        recs = when (jsort) { 1 -> recs.sortedBy { it.date }; 2 -> recs.sortedByDescending { it.eggs }; 3 -> recs.sortedBy { it.eggs }; else -> recs.sortedByDescending { it.date } }
        val head = card()
        head.addView(txt(jLabel, 15f, C.LEAF, true))
        head.addView(txt("${fmtFull(jFrom)} — ${fmtFull(jTo)}", 12f, C.MUT))
        head.addView(txt("${recs.size} ${plural(recs.size, "запись", "записи", "записей")} · ${recs.sumOf { it.eggs }} ${eggsW(recs.sumOf { it.eggs })}" +
                if (recs.isNotEmpty()) " · среднее ${n1(recs.sumOf { it.eggs }.toDouble() / recs.size)}" else "", 13f, C.CREAM2))
        list.addView(head)
        val shown = recs.take(jLimit)
        shown.forEach { r ->
            val d = pd(r.date)
            val c = card()
            c.addView(row(txt("${fmtDay(d)} · ${wd(d)}", 14f, C.CREAM, true),
                View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) },
                txt("${r.eggs}", 20f, if (r.eggs > 100) C.LEAF else C.YOLK2, true)))
            val parts = mutableListOf<String>()
            r.temp?.let { parts.add("${n1(it)}°") }
            r.pressure?.let { parts.add("${n0(it)} мм — ${presWord(it)}") }
            Wx.of(r.weather)?.let { parts.add("${it.icon} ${it.label}") }
            if (r.supps.isNotEmpty()) parts.add("${r.supps.size} доб.")
            if (parts.isNotEmpty()) c.addView(txt(parts.joinToString(" · "), 12f, C.CREAM2))
            c.addView(txt("${moonLabel(d)} · ${moonDay(d)}-е сутки", 12f, C.BERRY))
            if (r.note.isNotBlank()) c.addView(txt("📝 ${r.note}", 12f, C.MUT))
            c.addView(row(btn("✏️ Править") { editRec(r.date) }, btn("🗑 Удалить") { deleteRec(r.date) }))
            list.addView(c)
        }
        if (recs.size > shown.size) list.addView(wide(btn("Показать ещё ${recs.size - shown.size}") { jLimit += 150; rebuildJournal() }))
        if (recs.isEmpty()) {
            val e = card()
            e.addView(txt("За этот период записей нет", 14f, C.CREAM, true))
            val target = if (jFrom == jTo) jFrom else today()
            e.addView(gap()); e.addView(wide(btn("✅ Записать за ${fmtDay(target)}", true) { editRec(iso(target)) }))
            list.addView(e)
        }
    }
    private fun deleteRec(date: String) {
        lastDeleted = listOfNotNull(Store.records[date]); Store.records.remove(date); Store.save()
        Snackbar.make(scroll, "Удалено", Snackbar.LENGTH_LONG).setAction("Отменить") { lastDeleted.forEach { Store.records[it.date] = it }; Store.save(); show(0) }.show()
        rebuildJournal()
    }
    private fun editRec(date: String) {
        val r = Store.records[date] ?: Rec(date, 0, Store.hens, Store.ration.feeds, Store.ration.supps, null, null, "")
        val c = card()
        val eggs = field("Яиц", true, r.eggs.toString())
        val temp = field("°C", true, r.temp?.let { n1(it) } ?: "")
        val pres = field("мм рт. ст.", true, r.pressure?.let { n0(it) } ?: "")
        val note = field("Заметка", value = r.note)
        c.addView(txt(fmtFull(pd(date)), 16f, C.CREAM, true))
        c.addView(txt("${moonLabel(pd(date))} · ${moonDay(pd(date))}-е сутки", 12f, C.BERRY))
        c.addView(gap()); c.addView(eggs)
        c.addView(gap()); c.addView(row(temp, pres))
        c.addView(gap()); c.addView(note)
        val sv = ScrollView(this).apply { addView(c) }
        AlertDialog.Builder(this).setView(sv).setPositiveButton("Сохранить") { _, _ ->
            Store.records[date] = r.copy(
                eggs = eggs.text.toString().toIntOrNull() ?: 0,
                temp = temp.text.toString().replace(',', '.').toDoubleOrNull() ?: r.temp,
                pressure = pres.text.toString().replace(',', '.').toDoubleOrNull() ?: r.pressure,
                note = note.text.toString())
            Store.save(); beep(); show(0)
        }.setNegativeButton("Отмена", null).show()
    }

    private fun ration() {
        content.addView(txt("Рацион", 22f, C.CREAM, true))
        content.addView(txt("Подставляется каждый день, пока не смените", 13f, C.MUT)); content.addView(gap(12))
        val r = Store.ration; val c = card()
        c.addView(txt("Действует с ${fmtDay(pd(r.since))} · ${r.title}", 15f, C.LEAF, true)); c.addView(gap())
        c.addView(txt("Корма, кг/сутки: ${n1(r.feeds.sumOf { it.amount } / 1000)} · на голову ${n0(r.feeds.sumOf { it.amount } / Store.hens)} г", 13f, C.CREAM2))
        c.addView(gap()); c.addView(txt("КОРМА", 11f, C.MUT))
        r.feeds.forEach { c.addView(txt("• ${it.name} — ${n1(it.amount / 1000)} кг (${n1(it.amount / Store.hens)} г/гол)", 13f, C.CREAM)) }
        c.addView(gap()); c.addView(txt("ДОБАВКИ", 11f, C.MUT))
        r.supps.forEach { c.addView(txt("• ${it.name} — ${n1(it.amount)} ${it.unit} (${n1(it.amount / Store.hens)}/гол)", 13f, C.CREAM)) }
        c.addView(gap()); c.addView(wide(btn("✏️ Изменить рацион", true) { rationEditor() }))
        c.addView(wide(btn("📐 По норме для ${Store.hens} гол.") {
            fun it(k: String) = cat(k)!!.let { Item(it.key, it.name, (it.norm ?: 1.0) * Store.hens, it.unit) }
            Store.ration = Ration(iso(today()), "По норме", listOf(it("wheat"), it("barley"), it("corn"), it("pk1")), listOf(it("chalk"), it("shell"), it("bone_meal"), it("fish_meal"), it("sulfur"), it("salt"), it("ryabushka")))
            Store.save(); show(0) }))
        content.addView(c)
        content.addView(txt("Нормы — ориентир. Для премиксов сверяйтесь с инструкцией.", 11f, C.MUT))
    }
    private fun rationEditor() {
        val feeds = Store.ration.feeds.toMutableList(); val supps = Store.ration.supps.toMutableList()
        val c = card(); val title = field("Название", value = Store.ration.title)
        c.addView(title); c.addView(gap())
        val fl = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }; val sl = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun redraw() { fl.removeAllViews(); sl.removeAllViews()
            feeds.forEachIndexed { i, it -> fl.addView(row(txt("${it.name} ${n1(it.amount / 1000)}кг", 13f, C.CREAM), btn("✕") { feeds.removeAt(i); redraw() })) }
            supps.forEachIndexed { i, it -> sl.addView(row(txt("${it.name} ${n1(it.amount)}${it.unit}", 13f, C.CREAM), btn("✕") { supps.removeAt(i); redraw() })) } }
        redraw()
        c.addView(txt("КОРМА", 11f, C.MUT)); c.addView(fl); c.addView(wide(btn("+ корм") { pick(Kind.FEED) { feeds.add(it); redraw() } }))
        c.addView(gap()); c.addView(txt("ДОБАВКИ", 11f, C.MUT)); c.addView(sl); c.addView(wide(btn("+ добавка") { pick(Kind.SUPP) { supps.add(it); redraw() } }))
        val sv = ScrollView(this).apply { addView(c) }
        AlertDialog.Builder(this).setView(sv).setPositiveButton("Сохранить") { _, _ ->
            Store.ration = Ration(iso(today()), title.text.toString().ifBlank { "Рацион" }, feeds, supps); Store.save(); show(0)
        }.setNegativeButton("Отмена", null).show()
    }
    private fun pick(kind: Kind, add: (Item) -> Unit) {
        val items = CATALOG.filter { it.kind == kind }
        val lv = ListView(this).apply { adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_list_item_1, items.map { it.name + (it.norm?.let { n -> " · ${n1(n)}${it.unit}/гол" } ?: "") })
            setOnItemClickListener { _, _, p, _ -> val ct = items[p]; add(Item(ct.key, ct.name, (ct.norm ?: 1.0) * Store.hens, ct.unit)) } }
        AlertDialog.Builder(this).setTitle(if (kind == Kind.FEED) "Корм" else "Добавка").setView(lv).setNegativeButton("Закрыть", null).show()
    }

    private fun openMonthPicker(forJournal: Boolean) {
        val years = (Store.records.keys.map { it.substring(0, 4).toInt() } + today().year).distinct().sortedDescending()
        val opts = mutableListOf<Pair<String, Pair<LocalDate, LocalDate>>>()
        for (y in years) for (m in 12 downTo 1) {
            val first = LocalDate.of(y, m, 1)
            if (first.isAfter(today())) continue
            val last = first.withDayOfMonth(first.lengthOfMonth()).let { if (it.isAfter(today())) today() else it }
            opts.add(fmtMonth(first) to (first to last))
        }
        val lv = ListView(this).apply { adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_list_item_1, opts.map { it.first }) }
        val dlg = AlertDialog.Builder(this).setTitle(if (forJournal) "Журнал за месяц" else "Отчёт за месяц").setView(lv).setNegativeButton("Закрыть", null).create()
        lv.setOnItemClickListener { _, _, p, _ ->
            val f = opts[p].second.first; val l = opts[p].second.second
            dlg.dismiss()
            if (forJournal) setJournal(f, l, fmtMonth(f)) else { rFrom = f; rTo = l; show(0) }
        }
        dlg.show()
    }

    private fun reports() {
        content.addView(txt("Отчёты", 22f, C.CREAM, true)); content.addView(gap(12))
        val t = today()
        content.addView(row(
            btn("7") { rFrom = t.minusDays(6); rTo = t; show(0) },
            btn("30") { rFrom = t.minusDays(29); rTo = t; show(0) },
            btn("90") { rFrom = t.minusDays(89); rTo = t; show(0) },
            btn("Год") { rFrom = LocalDate.of(t.year, 1, 1); rTo = t; show(0) }))
        content.addView(wide(btn("📅 Выбрать месяц…") { openMonthPicker(false) }))
        content.addView(gap())
        val recs = Store.on(rFrom, rTo)
        val total = recs.sumOf { it.eggs }; val n = recs.size
        val span = days(rFrom, rTo) + 1
        val c = card()
        c.addView(txt("${fmtFull(rFrom)} — ${fmtFull(rTo)}", 14f, C.CREAM, true)); c.addView(gap())
        c.addView(txt("Всего: $total ${eggsW(total)}", 20f, C.YOLK2, true))
        c.addView(txt("Среднее/день: ${if (n > 0) n1(total.toDouble() / n) else "—"} · дней: $n · пропуски: ${span - n}", 13f, C.CREAM2))
        c.addView(txt("Яйценоскость: ${if (n > 0) n1(total.toDouble() / n / Store.hens * 100) else "—"}% · >100: ${recs.count { it.eggs > 100 }}", 13f, C.CREAM2))
        recs.maxByOrNull { it.eggs }?.let { c.addView(txt("Лучший: ${fmtDay(pd(it.date))} — ${it.eggs}", 13f, C.LEAF)) }
        content.addView(c)
        val cc = card()
        cc.addView(row(
            btn(if (chPres) "✓ Давление" else "Давление", chPres) { chPres = !chPres; show(0) },
            btn(if (chMoon) "✓ Луна" else "Луна", chMoon) { chMoon = !chMoon; show(0) }))
        cc.addView(gap())
        val ch = ChartView(this).apply {
            layoutParams = LinearLayout.LayoutParams(-1, dp(200))
            values = recs.map { it.eggs.toDouble() }
            labels = recs.map { fmtDay(pd(it.date)).substringBefore(' ') }
            pressure = recs.map { it.pressure }
            moon = recs.map { moonDay(pd(it.date)).toDouble() }
            phases = recs.map { moonPhase(pd(it.date)) }
            showPres = chPres; showMoon = chMoon
        }
        cc.addView(ch)
        if (chPres || chMoon) cc.addView(txt(
            (if (chPres) "голубая — давление, подписи справа в мм; " else "") +
                    (if (chMoon) "розовая — лунный день, значки 🌑🌓🌕🌗 mark смены фаз" else ""), 11f, C.MUT))
        content.addView(cc)
        val wc = card(); wc.addView(txt("Погода и сбор", 14f, C.CREAM, true))
        recs.filter { it.weather != null }.groupBy { it.weather!! }.forEach { (k, l) ->
            val w = Wx.of(k)
            wc.addView(txt("${w?.icon ?: ""} ${w?.label ?: k}: ${n1(l.sumOf { it.eggs }.toDouble() / l.size)} яиц · ${l.size} дн", 13f, C.CREAM2)) }
        if (recs.any { it.pressure != null }) {
            val pa = recs.mapNotNull { it.pressure }.average()
            wc.addView(txt("Давление среднее: ${n0(pa)} мм рт. ст. — ${presWord(pa)}", 13f, C.SKY))
            val lo = recs.filter { it.pressure != null && it.pressure!! < 750 }
            val hi = recs.filter { it.pressure != null && it.pressure!! > 770 }
            val no = recs.filter { it.pressure != null && it.pressure!! >= 750 && it.pressure!! <= 770 }
            if (lo.isNotEmpty()) wc.addView(txt("Пониженное: ${n1(lo.sumOf { it.eggs }.toDouble() / lo.size)} яиц · ${lo.size} дн", 13f, C.CREAM2))
            if (no.isNotEmpty()) wc.addView(txt("Нормальное: ${n1(no.sumOf { it.eggs }.toDouble() / no.size)} яиц · ${no.size} дн", 13f, C.CREAM2))
            if (hi.isNotEmpty()) wc.addView(txt("Повышенное: ${n1(hi.sumOf { it.eggs }.toDouble() / hi.size)} яиц · ${hi.size} дн", 13f, C.CREAM2))
        }
        content.addView(wc)
        val mc = card(); mc.addView(txt("Луна и сбор", 14f, C.CREAM, true))
        mc.addView(txt("Сегодня: ${moonLabel(t)} · ${moonDay(t)}-е сутки", 12f, C.BERRY))
        mc.addView(gap())
        for (g in 0..7) {
            val gr = recs.filter { moonPhase(pd(it.date)) == g }
            if (gr.isNotEmpty()) mc.addView(txt("${MOON_ICONS[g]} ${MOON_PHASES[g]}: ${n1(gr.sumOf { it.eggs }.toDouble() / gr.size)} яиц · ${gr.size} дн", 13f, C.CREAM2))
        }
        content.addView(mc)
        val sc = card(); sc.addView(txt("Добавки: с ней / без", 14f, C.CREAM, true))
        recs.flatMap { it.supps.map { s -> s.key to s.name } }.distinct().take(8).forEach { (k, name) ->
            val w = recs.filter { r -> r.supps.any { it.key == k } }; val wo = recs.filter { r -> r.supps.none { it.key == k } }
            if (w.isNotEmpty() && wo.isNotEmpty()) sc.addView(txt("$name: ${n1(w.sumOf { it.eggs }.toDouble() / w.size)} / ${n1(wo.sumOf { it.eggs }.toDouble() / wo.size)}", 13f, C.CREAM2)) }
        content.addView(sc)
        content.addView(row(btn("📄 CSV") { exportCsv(recs) }, btn("📤 Текст") { share(recs) }))
    }
    private fun exportCsv(recs: List<Rec>) {
        val sb = StringBuilder("date,eggs,hens,feed_g,temp,pressure_mmhg,weather,moon_day,moon_phase,note\n")
        recs.forEach { sb.append("${it.date},${it.eggs},${it.hens},${it.feedG.roundToInt()},${it.temp ?: ""},${it.pressure?.let { n0(it) } ?: ""},${Wx.of(it.weather)?.label ?: ""},${moonDay(pd(it.date))},${MOON_PHASES[moonPhase(pd(it.date))]},\"${it.note}\"\n") }
        pendingCsv = sb.toString()
        startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).setType("text/csv").putExtra(Intent.EXTRA_TITLE, "nesushka.csv"), 21)
    }
    private fun share(recs: List<Rec>) {
        val total = recs.sumOf { it.eggs }
        val text = "🥚 Несушка v$APP_VERSION\n${fmtFull(rFrom)} — ${fmtFull(rTo)}\nВсего $total ${eggsW(total)}\nСреднее ${if (recs.isNotEmpty()) n1(total.toDouble() / recs.size) else "—"}/день\nСтадо ${Store.hens} гол."
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Отчёт"))
    }
    override fun onActivityResult(rc: Int, res: Int, data: Intent?) {
        super.onActivityResult(rc, res, data)
        if (rc == 21 && res == RESULT_OK && data?.data != null) runCatching { contentResolver.openOutputStream(data.data!!)?.use { it.write(pendingCsv.toByteArray()) }; toast("CSV сохранён") }
        if (rc == 22 && res == RESULT_OK && data?.data != null) runCatching {
            val t = contentResolver.openInputStream(data.data!!)?.bufferedReader()?.use { it.readText() } ?: ""
            val n = runCatching { Store.importJson(t, pendingReplace) }.getOrElse { Store.importCsv(t, pendingReplace) }
            toast(if (n > 0) "Импортировано: $n ${plural(n, "запись", "записи", "записей")}" else "Корректных строк не найдено")
            jFrom = Store.firstDate(); jLabel = "Всё время"
            show(0)
        }
    }

    private fun settings() {
        content.addView(txt("Настройки", 22f, C.CREAM, true)); content.addView(gap(12))
        val c = card(); c.addView(txt("Стадо", 14f, C.CREAM, true))
        val h = field("Голов", true, Store.hens.toString()); c.addView(h)
        c.addView(wide(btn("Сохранить стадо") { Store.hens = (h.text.toString().toIntOrNull() ?: 120).coerceIn(1, 999); Store.save(); show(0) }))
        content.addView(c)
        val rc = card(); rc.addView(txt("Напоминание", 14f, C.CREAM, true))
        val on = CheckBox(this).apply { text = "Напоминать, если сбор не записан"; setTextColor(C.CREAM); isChecked = Store.reminderOn }
        rc.addView(on); rc.addView(wide(btn("Время: ${Store.reminderTime}") {
            val p = Store.reminderTime.split(":"); TimePickerDialog(this, { _, hh, mm -> Store.reminderTime = "%02d:%02d".format(hh, mm); Store.save(); Reminder.schedule(this); show(0) }, p[0].toInt(), p[1].toInt(), true).show() }))
        rc.addView(wide(btn("🔔 Проверить") { Notify.show(this, "🥚 Тест", "Так выглядит напоминание") }))
        on.setOnCheckedChangeListener { _, v -> Store.reminderOn = v; Store.save(); Reminder.schedule(this) }
        content.addView(rc)
        val lc = card(); lc.addView(txt("Местоположение и погода", 14f, C.CREAM, true))
        lc.addView(txt(if (Store.lat != null) "📍 ${n1(Store.lat!!)}, ${n1(Store.lon!!)} ${Store.place}" else "Не задано", 13f, C.CREAM2))
        lc.addView(wide(btn("📍 Определить") { locate() }))
        lc.addView(wide(btn("🌦 Подтянуть погоду: последний месяц") { backfill(today().minusDays(29), today()) }))
        lc.addView(wide(btn("🌦 Подтянуть погоду: весь год") { backfill(LocalDate.of(today().year, 1, 1), today()) }))
        lc.addView(txt("Архив погоды отстаёт на 2–5 дней: самые свежие дни могут не заполниться.", 11f, C.MUT))
        content.addView(lc)
        val dc = card(); dc.addView(txt("Данные", 14f, C.CREAM, true))
        dc.addView(wide(btn("📥 Импорт CSV") { askImport(false) }))
        dc.addView(wide(btn("📥 Импорт с заменой") { askImport(true) }))
        dc.addView(gap())
        dc.addView(wide(btn("🗑 Очистить записи") { AlertDialog.Builder(this).setMessage("Удалить все записи?").setPositiveButton("Да") { _, _ -> Store.records.clear(); Store.save(); show(0) }.setNegativeButton("Нет", null).show() }))
        dc.addView(wide(btn("🌱 Демо-данные") { Store.seed(); Store.save(); jFrom = Store.firstDate(); jLabel = "Всё время"; show(0) }))
        content.addView(dc)
        content.addView(txt("Несушка v$APP_VERSION · данные на телефоне · погода Open-Meteo", 11f, C.MUT))
    }
    private fun askImport(replace: Boolean) {
        pendingReplace = replace
        runCatching { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 22) }
            .onFailure { toast("Не удалось открыть выбор файла") }
    }

    private fun locate() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) { requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), 12); return }
        val lm = getSystemService(LocationManager::class.java)
        val loc = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
        if (loc != null) { Store.lat = (loc.latitude * 100).roundToInt() / 100.0; Store.lon = (loc.longitude * 100).roundToInt() / 100.0; Store.place = ""; Store.save(); toast("Местоположение сохранено"); show(0) }
        else toast("Включите геолокацию или попробуйте позже")
    }
    override fun onRequestPermissionsResult(rc: Int, p: Array<out String>, g: IntArray) {
        super.onRequestPermissionsResult(rc, p, g)
        if (rc == 12 && g.isNotEmpty() && g[0] == PackageManager.PERMISSION_GRANTED) locate()
    }
    private fun backfill(from: LocalDate, to: LocalDate) {
        val la = Store.lat ?: run { toast("Сначала укажите местоположение"); return }
        val lo = Store.lon ?: return
        toast("Забираю погоду…")
        io.execute {
            runCatching {
                val recent = days(from, today()) <= 85
                val base = if (recent) "https://api.open-meteo.com/v1/forecast" else "https://archive-api.open-meteo.com/v1/archive"
                val u = "$base?latitude=$la&longitude=$lo&start_date=${iso(from)}&end_date=${iso(to)}&daily=weather_code,temperature_2m_mean,pressure_msl_mean&timezone=auto"
                val cn = URL(u).openConnection() as HttpURLConnection; cn.connectTimeout = 15000; cn.readTimeout = 20000
                val o = JSONObject(cn.inputStream.bufferedReader().use { it.readText() }).getJSONObject("daily")
                val times = o.getJSONArray("time"); val codes = o.getJSONArray("weather_code")
                val mean = o.optJSONArray("temperature_2m_mean"); val pr = o.optJSONArray("pressure_msl_mean")
                val out = mutableListOf<Pair<String, Triple<Double?, String?, Double?>>>()
                for (i in 0 until times.length()) {
                    val date = times.getString(i)
                    val tt = if (mean != null && !mean.isNull(i)) mean.getDouble(i) else null
                    val pp = if (pr != null && !pr.isNull(i)) (pr.getDouble(i) * 0.750062).roundToInt().toDouble() else null
                    out.add(date to Triple(tt?.let { (it * 10).roundToInt() / 10.0 }, wmo(codes.getInt(i)), pp))
                }
                main.post { Store.putWxMany(out); toast("Погода проставлена: ${out.size} ${daysW(out.size)}"); show(0) }
            }.onFailure { main.post { toast("Не удалось забрать погоду за период") } }
        }
    }
    private fun fetchWx(d: LocalDate, done: (Double?, Wx?, Double?) -> Unit) {
        val la = Store.lat ?: run { toast("Сначала укажите местоположение"); return }
        val lo = Store.lon ?: return
        io.execute {
            runCatching {
                val recent = days(d, today()) <= 85
                val base = if (recent) "https://api.open-meteo.com/v1/forecast" else "https://archive-api.open-meteo.com/v1/archive"
                val u = "$base?latitude=$la&longitude=$lo&start_date=${iso(d)}&end_date=${iso(d)}&daily=weather_code,temperature_2m_mean,pressure_msl_mean&timezone=auto"
                val cn = URL(u).openConnection() as HttpURLConnection; cn.connectTimeout = 12000; cn.readTimeout = 15000
                val o = JSONObject(cn.inputStream.bufferedReader().use { it.readText() }).getJSONObject("daily")
                val mean = o.optJSONArray("temperature_2m_mean")
                val t = if (mean != null && !mean.isNull(0)) mean.getDouble(0) else null
                val pr = o.optJSONArray("pressure_msl_mean")
                val pmm = if (pr != null && !pr.isNull(0)) (pr.getDouble(0) * 0.750062).roundToInt().toDouble() else null
                val w = Wx.of(wmo(o.getJSONArray("weather_code").getInt(0)))
                val t2 = t?.let { (it * 10).roundToInt() / 10.0 }
                main.post { Store.putWx(iso(d), t2, w?.key, pmm); done(t2, w, pmm) }
            }.onFailure { main.post { toast("Погода недоступна — введите вручную") } }
        }
    }
    private fun wmo(c: Int) = when { c <= 1 -> "sun"; c <= 3 -> "cloud"; c == 45 || c == 48 -> "fog"; c in 51..67 || c in 80..82 || c >= 95 -> "rain"; c in 71..77 || c == 85 || c == 86 -> "snow"; else -> "cloud" }

    private fun beep() { runCatching { android.media.ToneGenerator(android.media.AudioManager.STREAM_MUSIC, 40).startTone(android.media.ToneGenerator.TONE_PROP_ACK, 90) } }
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}

object Notify {
    fun channel(c: Context) { val nm = c.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel("nes") == null) nm.createNotificationChannel(NotificationChannel("nes", "Сбор яиц", NotificationManager.IMPORTANCE_DEFAULT)) }
    fun show(c: Context, title: String, body: String) { channel(c)
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val pi = PendingIntent.getActivity(c, 7, Intent(c, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        androidx.core.app.NotificationManagerCompat.from(c).notify(41, NotificationCompat.Builder(c, "nes").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(title).setContentText(body).setAutoCancel(true).setContentIntent(pi).build()) }
}
object Reminder {
    fun schedule(c: Context) { val am = c.getSystemService(AlarmManager::class.java); val pi = PendingIntent.getBroadcast(c, 1, Intent(c, ReminderReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        runCatching { am.cancel(pi) }; if (!Store.reminderOn) return
        val t = runCatching { LocalTime.parse(Store.reminderTime) }.getOrDefault(LocalTime.of(19, 0))
        var dt = LocalDateTime.of(LocalDate.now(), t); if (!dt.isAfter(LocalDateTime.now())) dt = dt.plusDays(1)
        val at = dt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        runCatching { if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) else am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) } }
}
class ReminderReceiver : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent?) { Store.init(c)
    val t = iso(today()); if (Store.reminderOn && !Store.records.containsKey(t) && Store.lastReminded != t) { Notify.show(c, "🥚 Пора собрать яйца!", "За ${fmtDay(today())} ещё нет записи. ${moonLabel(today())}."); Store.lastReminded = t; Store.save() }
    Reminder.schedule(c) } }
class BootReceiver : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent?) { if (i?.action == Intent.ACTION_BOOT_COMPLETED) { Store.init(c); Reminder.schedule(c) } } }