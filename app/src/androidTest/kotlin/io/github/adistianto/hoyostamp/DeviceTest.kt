package io.github.adistianto.hoyostamp

import android.content.Context
import android.content.Intent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK
import android.webkit.CookieManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
import androidx.work.WorkManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** What only a real Android can prove: Keystore, the browser's cookies and the background schedule. */
@RunWith(AndroidJUnit4::class)
class DeviceTest {
    private val context = getInstrumentation().targetContext
    private val store = Store(context)

    @Before @After fun reset() {
        CheckInWorker.stop(context)
        store.logOut()
        getInstrumentation().runOnMainSync(::clearBrowser)
    }

    @Test fun sessionIsEncryptedAndReadable() {
        store.logIn(Session("ltoken_v2=secret; ltuid_v2=1", "agent"))
        assertEquals("ltoken_v2=secret; ltuid_v2=1", store.session()?.cookie)
        val raw = context.getSharedPreferences("hoyostamp", Context.MODE_PRIVATE).all.toString()
        assertFalse("secret" in raw)
        store.logOut()
        assertNull(store.session())
    }

    @Test fun openingTheAppSchedulesDailyWork() {
        store.logIn(Session("ltoken_v2=x; ltuid_v2=1", "agent"))
        openApp()
        waitUntil("daily work") { scheduled() }
        CheckInWorker.stop(context)
        waitUntil("work cancelled") { !scheduled() }
    }

    @Test fun loginCookieEndsUpInTheStore() {
        openApp()
        getInstrumentation().runOnMainSync {
            val cookies = CookieManager.getInstance()
            listOf("ltoken_v2=abc", "ltuid_v2=42", "cookie_token_v2=never").forEach { cookies.setCookie("https://www.hoyolab.com/", "$it; Domain=.hoyolab.com; Path=/; Secure; HttpOnly") }
        }
        val screen = getInstrumentation().uiAutomation
        waitUntil("login button") {
            screen.rootInActiveWindow?.find(context.getString(R.string.log_in))?.let { node ->
                generateSequence(node) { it.parent }.firstOrNull { it.isClickable }?.performAction(ACTION_CLICK)
            } == true
        }
        waitUntil("session stored") { store.session() != null }
        assertEquals("ltoken_v2=abc; ltuid_v2=42", store.session()?.cookie)
        waitUntil("browser cleared") { CookieManager.getInstance().getCookie("https://www.hoyolab.com/") == null }
    }

    // Not startActivitySync: it waits for the screen to stop moving, and the scenes never do.
    private fun openApp() = context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))

    // Compose does not answer findAccessibilityNodeInfosByText.
    private fun AccessibilityNodeInfo.find(label: String): AccessibilityNodeInfo? =
        if (text?.toString() == label) this else (0 until childCount).firstNotNullOfOrNull { getChild(it)?.find(label) }

    private fun scheduled() = WorkManager.getInstance(context).getWorkInfosForUniqueWork("check-in-daily").get().any { !it.state.isFinished }

    private fun waitUntil(what: String, check: () -> Boolean) {
        val end = System.currentTimeMillis() + 300_000
        while (!check()) {
            assertTrue("timed out waiting for $what", System.currentTimeMillis() < end)
            Thread.sleep(500)
        }
    }
}
