package bananaone.hoyostamp

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.json.JSONException
import org.json.JSONObject

enum class Game(val title: String, val api: String, val actId: String, val signGame: String) {
    GENSHIN("Genshin Impact", "https://sg-hk4e-api.hoyolab.com/event/sol", "e202102251931481", "hk4e"),
    STAR_RAIL("Honkai: Star Rail", "https://sg-public-api.hoyolab.com/event/luna/os", "e202303301540311", "hkrpg"),
    ZENLESS("Zenless Zone Zero", "https://sg-public-api.hoyolab.com/event/luna/zzz/os", "e202406031448091", "zzz"),
    HONKAI_3RD("Honkai Impact 3rd", "https://sg-public-api.hoyolab.com/event/mani", "e202110291205111", "bh3"),
    THEMIS("Tears of Themis", "https://sg-public-api.hoyolab.com/event/luna/nxx/os", "e202202281857121", "nxx"),
    PETIT_PLANET("Petit Planet", "https://sg-act-public-api.hoyolab.com/event/luna/hyg/os", "e202611201450041", "hyg"),
}

enum class Status { CLAIMED, ALREADY_CLAIMED, NOT_PLAYED, LOGIN, CAPTCHA, ERROR }

data class Stamp(
    val date: LocalDate,
    val status: Status,
    /** What HoYoLAB said. Empty when it did not answer. */
    val error: String = "",
    val reward: String = "",
    val days: Int = 0,
) {
    val claimed get() = status == Status.CLAIMED || status == Status.ALREADY_CLAIMED
    val done get() = claimed || status == Status.NOT_PLAYED
    val claimedToday get() = claimed && date == today()
    val needsYou get() = !done && date == today()
}

/** Check-in resets at midnight UTC+8. */
fun today(now: Instant = Instant.now()): LocalDate = now.atOffset(ZoneOffset.ofHours(8)).toLocalDate()

fun interface Http {
    /** POSTs [body], or GETs when it is null. Returns the HTTP status and response text. */
    fun call(url: String, headers: Map<String, String>, body: String?): Pair<Int, String>
}

val realHttp = Http { url, headers, body ->
    val c = URL(url).openConnection() as HttpURLConnection
    try {
        c.connectTimeout = 15_000
        c.readTimeout = 15_000
        c.instanceFollowRedirects = "Cookie" !in headers // never carry the session to another host
        headers.forEach(c::setRequestProperty)
        if (body != null) {
            c.doOutput = true
            c.outputStream.use { it.write(body.toByteArray()) }
        }
        val code = c.responseCode
        code to (if (code < 400) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
    } finally {
        c.disconnect()
    }
}

/** Throws [IOException] when the failure is temporary and worth retrying. */
fun checkIn(game: Game, session: Session, date: LocalDate, http: Http): Stamp {
    val headers = mapOf(
        "Cookie" to session.cookie,
        "User-Agent" to session.userAgent,
        "Content-Type" to "application/json",
        "Origin" to "https://act.hoyolab.com",
        "Referer" to "https://act.hoyolab.com/",
        "x-rpc-signgame" to game.signGame,
    )
    val (code, text) = http.call("${game.api}/sign?lang=en-us", headers, """{"act_id":"${game.actId}"}""")
    if (code >= 500) throw IOException("HTTP $code")
    if (code != 200) return Stamp(date, Status.ERROR, "HTTP $code")
    val stamp = try {
        parseSign(JSONObject(text), date)
    } catch (_: JSONException) {
        Stamp(date, Status.ERROR, "unexpected answer")
    }
    if (!stamp.claimed) return stamp

    // The reward is decoration: the claim already succeeded, so a failure here is ignored.
    return runCatching {
        fun get(path: String) = JSONObject(http.call("${game.api}/$path?lang=en-us&act_id=${game.actId}", headers, null).second).getJSONObject("data")
        val days = get("info").getInt("total_sign_day")
        val award = get("home").getJSONArray("awards").getJSONObject(days - 1)
        stamp.copy(days = days, reward = "${award.getString("name")} ×${award.getInt("cnt")}")
    }.getOrDefault(stamp)
}

private fun parseSign(json: JSONObject, date: LocalDate): Stamp {
    val data = json.optJSONObject("data")
    val risk = data?.optJSONObject("gt_result") ?: data
    // A CAPTCHA demand arrives with retcode 0, so it must be checked before success.
    if (risk != null && (risk.optBoolean("is_risk") || risk.optInt("risk_code") != 0)) return Stamp(date, Status.CAPTCHA)
    return when (val retcode = json.getInt("retcode")) {
        0 -> Stamp(date, Status.CLAIMED)
        -5003 -> Stamp(date, Status.ALREADY_CLAIMED) // by hand, on another device, or by a request whose answer got lost
        -10002 -> Stamp(date, Status.NOT_PLAYED)
        -100 -> Stamp(date, Status.LOGIN)
        else -> Stamp(date, Status.ERROR, "${json.optString("message")} ($retcode)")
    }
}

/**
 * Checks in each of the [games] not done today. Returns false when something should be retried soon.
 * On the [lastTry] a game that still gets no answer is saved as a problem, so the user hears about it.
 */
fun checkInAll(session: Session, games: List<Game>, stamps: Map<Game, Stamp>, lastTry: Boolean, http: Http, save: (Game, Stamp) -> Unit): Boolean {
    val date = today()
    var complete = true
    for (game in games) {
        if (stamps[game]?.let { it.done && it.date == date } == true) continue
        try {
            save(game, checkIn(game, session, date, http))
        } catch (_: IOException) {
            if (lastTry) save(game, Stamp(date, Status.ERROR)) else complete = false
        }
    }
    return complete
}

/** The name on the HoYoLAB profile, or null when it cannot be read. */
fun nickname(session: Session, http: Http): String? = runCatching {
    val headers = mapOf("Cookie" to session.cookie, "User-Agent" to session.userAgent, "Referer" to HOYOLAB)
    JSONObject(http.call("https://bbs-api-os.hoyolab.com/community/painter/wapi/user/full", headers, null).second)
        .getJSONObject("data").getJSONObject("user_info").getString("nickname").ifBlank { null }
}.getOrNull()

/** The newest release that has a file to install, or null when GitHub does not say. GitHub learns nothing about the user or phone. */
fun latestVersion(http: Http): String? = runCatching {
    val release = JSONObject(http.call("https://api.github.com/repos/${GITHUB.substringAfter(".com/")}/releases/latest", mapOf("User-Agent" to "HoyoStamp"), null).second)
    release.getString("tag_name").removePrefix("v").takeIf { release.getJSONArray("assets").length() > 0 }
}.getOrNull()

/** Compares versions by number, so that 1.10 comes after 1.9. */
fun isNewer(version: String, than: String): Boolean {
    val (a, b) = listOf(version, than).map { v -> v.split(".").map { it.toIntOrNull() ?: 0 } }
    val i = (0 until maxOf(a.size, b.size)).firstOrNull { a.getOrElse(it) { 0 } != b.getOrElse(it) { 0 } } ?: return false
    return a.getOrElse(i) { 0 } > b.getOrElse(i) { 0 }
}
