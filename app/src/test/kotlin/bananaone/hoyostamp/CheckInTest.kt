package bananaone.hoyostamp

import java.io.IOException
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CheckInTest {
    private val session = Session("ltoken_v2=x", "agent")
    private fun sign(body: String, code: Int = 200) = checkIn(Game.GENSHIN, session, today(), Http { _, _, _ -> code to body })

    @Test fun mapsAnswers() {
        assertEquals(Status.CLAIMED, sign("""{"retcode":0,"data":null}""").status)
        assertEquals(Status.ALREADY_CLAIMED, sign("""{"retcode":-5003,"data":null}""").status)
        assertEquals(Status.NOT_PLAYED, sign("""{"retcode":-10002,"data":null}""").status)
        assertEquals(Status.LOGIN, sign("""{"retcode":-100,"data":null}""").status)
        assertEquals("Oops (-1)", sign("""{"retcode":-1,"message":"Oops","data":null}""").error)
        assertEquals(Status.ERROR, sign("<html>").status)
        assertEquals(Status.ERROR, sign("", 404).status)
        assertThrows(IOException::class.java) { sign("", 503) }
    }

    @Test fun captchaIsNotSuccess() {
        for (data in listOf("""{"gt_result":{"is_risk":true}}""", """{"is_risk":true}""", """{"risk_code":5001}""")) {
            assertEquals(Status.CAPTCHA, sign("""{"retcode":0,"data":$data}""").status)
        }
        assertEquals(Status.CLAIMED, sign("""{"retcode":0,"data":{"is_risk":false,"risk_code":0}}""").status)
    }

    @Test fun readsReward() {
        val stamp = checkIn(Game.GENSHIN, session, today()) { url, _, _ ->
            200 to when {
                "/info" in url -> """{"data":{"total_sign_day":2}}"""
                "/home" in url -> """{"data":{"awards":[{"name":"Mora","cnt":5},{"name":"Primogem","cnt":20}]}}"""
                else -> """{"retcode":0,"data":null}"""
            }
        }
        assertEquals("Primogem ×20", stamp.reward)
        assertEquals(2, stamp.days)
    }

    @Test fun dayChangesAtMidnightUtc8() {
        assertEquals("2026-01-01", today(Instant.parse("2026-01-01T15:59:00Z")).toString())
        assertEquals("2026-01-02", today(Instant.parse("2026-01-01T16:00:00Z")).toString())
    }

    @Test fun oneOfflineGameDoesNotStopTheRest() {
        val stamps = mutableMapOf<Game, Stamp>()
        val flaky = Http { url, _, _ -> if (url.startsWith(Game.ZENLESS.api)) throw IOException() else 200 to """{"retcode":0,"data":null}""" }
        assertFalse(checkInAll(session, Game.entries, stamps, false, flaky, stamps::put))
        assertEquals(Game.entries - Game.ZENLESS, stamps.keys.toList())

        val asked = mutableListOf<String>()
        assertTrue(checkInAll(session, Game.entries, stamps, false, { url, _, _ -> asked += url; 200 to """{"retcode":-10002}""" }, stamps::put))
        assertEquals(listOf("${Game.ZENLESS.api}/sign?lang=en-us"), asked)
    }

    @Test fun silentServerBecomesAProblem() {
        val stamps = mutableMapOf<Game, Stamp>()
        assertTrue(checkInAll(session, Game.entries, stamps, true, { _, _, _ -> throw IOException() }, stamps::put))
        assertTrue(stamps.values.all { it.needsYou })
    }

    @Test fun tellsOnlyWhatNeedsTheUser() {
        val resources = RuntimeEnvironment.getApplication().resources
        val fine = mapOf(Game.GENSHIN to Stamp(today(), Status.CLAIMED), Game.THEMIS to Stamp(today(), Status.NOT_PLAYED))
        assertNull(fine.problems(resources))
        assertNull(mapOf(Game.GENSHIN to Stamp(today().minusDays(1), Status.ERROR)).problems(resources))
        assertTrue((fine + (Game.ZENLESS to Stamp(today(), Status.CAPTCHA))).problems(resources)!!.startsWith("Zenless Zone Zero: "))
        val expired = Game.entries.associateWith { Stamp(today(), Status.LOGIN) }
        assertEquals(resources.getString(R.string.problem_login), expired.problems(resources)) // once, not six times
    }

    @Test fun gamesKeepTheirOrderAndStayOff() {
        val store = Store(RuntimeEnvironment.getApplication())
        Game.entries.forEach { store.save(it, Stamp(today(), Status.LOGIN)) }
        val order = Game.entries.move(Game.PETIT_PLANET, Game.GENSHIN)
        store.arrange(order, setOf(Game.GENSHIN))
        store.logOut()
        Game.entries.forEach { store.save(it, Stamp(today(), Status.ERROR)) }
        assertEquals(order - Game.GENSHIN, store.snapshot().games)
        assertEquals(order - Game.GENSHIN, store.snapshot().stamps.keys.toList())
        assertEquals(listOf(Game.STAR_RAIL, Game.ZENLESS, Game.GENSHIN), listOf(Game.GENSHIN, Game.STAR_RAIL, Game.ZENLESS).move(Game.GENSHIN, Game.ZENLESS))

        val asked = mutableListOf<String>()
        checkInAll(session, store.snapshot().games, emptyMap(), false, { url, _, _ -> asked += url; 200 to """{"retcode":-10002}""" }, { _, _ -> })
        assertEquals(5, asked.size)
        assertFalse(asked.any { it.startsWith(Game.GENSHIN.api) })
    }

    @Test fun knowsWhoIsLoggedIn() {
        assertEquals("Lumine", nickname(session) { _, _, _ -> 200 to """{"retcode":0,"data":{"user_info":{"uid":"1","nickname":"Lumine"}}}""" })
        assertNull(nickname(session) { _, _, _ -> 200 to """{"retcode":-100,"data":null}""" })
        assertNull(nickname(session) { _, _, _ -> throw IOException() })
        assertEquals("42", Session("ltoken_v2=a; ltuid_v2=42", "").accountId)
    }

    @Test fun tellsOfAnUpdateOnce() {
        fun answer(tag: String, assets: String) = latestVersion { _, headers, _ ->
            assertEquals(mapOf("User-Agent" to "HoyoStamp"), headers) // no login, no phone model
            200 to """{"tag_name":"$tag","assets":$assets}"""
        }
        assertEquals("99.1", answer("v99.1", "[{}]"))
        assertNull(answer("v99.1", "[]")) // the file is still being built
        assertNull(latestVersion { _, _, _ -> 403 to "{}" })
        assertTrue(isNewer("1.10", "1.9") && isNewer("2.0", "1.9") && isNewer("1.1.1", "1.1"))
        assertFalse(isNewer("1.1", "1.1") || isNewer("1.1", "1.1.0") || isNewer("1.0", "1.1") || isNewer("nightly", "1.1"))

        val store = Store(RuntimeEnvironment.getApplication())
        assertFalse(store.setLatest("1.0"))
        assertNull(store.snapshot().update)
        assertTrue(store.setLatest("99.1"))
        assertFalse(store.setLatest("99.1"))
        assertEquals("99.1", store.snapshot().update)
        assertTrue(store.startDailyQuestions())
        assertFalse(store.startDailyQuestions())
    }

    @Test fun keepsOnlySessionCookies() {
        assertEquals("ltoken_v2=a; ltuid_v2=1", sessionCookie("cookie_token_v2=secret; ltoken_v2=a; _ga=x; ltuid_v2=1"))
        assertNull(sessionCookie("ltuid_v2=1; _ga=x"))
        assertNull(sessionCookie(null))
    }

    @Test fun stampsSurviveStorage() {
        val stamp = Stamp(today(), Status.CLAIMED, reward = "Mora ×5", days = 3)
        val store = Store(RuntimeEnvironment.getApplication())
        store.save(Game.THEMIS, stamp)
        assertEquals(mapOf(Game.THEMIS to stamp), store.snapshot().stamps)
        assertTrue(store.shouldNotify("a"))
        assertFalse(store.shouldNotify("a"))

        store.setRewardNews(true)
        store.setPaused(true)
        store.setSetupSeen()
        store.logOut()
        assertEquals(Snapshot(rewardNews = true), store.snapshot()) // logging out keeps settings only
    }
}
