package io.github.adistianto.hoyostamp

import android.appwidget.AppWidgetHostView
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.compose.material3.adaptive.HingeInfo
import androidx.compose.material3.adaptive.Posture
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.percentOffset
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.view.children
import androidx.glance.ExperimentalGlanceApi
import androidx.glance.appwidget.compose
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/** Draws every screen at phone, foldable and laptop sizes into app/build/screens for a look by eye. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = PHONE)
class ScreenTest {
    @get:Rule val compose = createComposeRule()

    private val claimed = mapOf(
        Game.GENSHIN to "Primogem ×20", Game.STAR_RAIL to "Stellar Jade ×20", Game.ZENLESS to "Polychrome ×20",
        Game.HONKAI_3RD to "Crystals ×20", Game.THEMIS to "Stellin ×2000", Game.PETIT_PLANET to "",
    ).mapValues { Stamp(today(), Status.CLAIMED, reward = it.value, days = 12) }

    private fun show(name: String, stamps: Map<Game, Stamp>, first: Game? = null, keepAlive: KeepAlive = KeepAlive(), actions: Actions = Actions(), loggedIn: Boolean = true, posture: Posture = Posture(), paused: Boolean = false, setupSeen: Boolean = true) {
        // A game shows first when those before it are not played.
        val shown = stamps.mapValues { (g, s) -> if (first != null && g < first) s.copy(status = Status.NOT_PLAYED) else s }
        compose.mainClock.autoAdvance = false
        compose.setContent { HoyoStamp(Snapshot(loggedIn, shown, paused = paused, setupSeen = setupSeen), false, keepAlive, actions, posture) }
        compose.mainClock.advanceTimeBy(4000)
        save(name)
    }

    private fun save(name: String, image: Bitmap = compose.onRoot().captureToImage().asAndroidBitmap()) {
        val file = File("build/screens/$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun welcome() = show("welcome", emptyMap(), loggedIn = false)
    @Test fun genshin() = show("phone-genshin", claimed)
    @Test fun starRail() = show("phone-starrail", claimed, Game.STAR_RAIL)
    @Test fun zenless() = show("phone-zenless", claimed, Game.ZENLESS)
    @Test fun honkai() = show("phone-honkai", claimed, Game.HONKAI_3RD)
    @Test fun themis() = show("phone-themis", claimed, Game.THEMIS)
    @Test fun petitPlanet() = show("phone-petit", claimed, Game.PETIT_PLANET)

    @Test fun problemOffersTheFix() {
        var opened = false
        show("phone-captcha", claimed + (Game.GENSHIN to Stamp(today(), Status.CAPTCHA)), keepAlive = KeepAlive(false, false), actions = Actions(logIn = { opened = true }))
        compose.onNodeWithText("Check in by hand").performScrollTo().performClick()
        assertTrue(opened)
    }

    @Test fun opensOnTheGameThatNeedsYou() {
        show("phone-error", claimed + (Game.ZENLESS to Stamp(today(), Status.ERROR)))
        compose.onNodeWithText("Try again").assertIsDisplayed()
    }

    @Test fun noCharactersIsNotAClaim() {
        show("phone-no-characters", Game.entries.associateWith { Stamp(today(), Status.NOT_PLAYED) })
        compose.onNodeWithText("No characters found", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Claimed today").assertDoesNotExist()
    }

    @Test fun loggingOutAsksFirst() {
        var out = false
        show("phone-waiting", emptyMap(), actions = Actions(logOut = { out = true }))
        compose.onNodeWithContentDescription("Menu").performClick()
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithText("Log out").performClick()
        compose.mainClock.advanceTimeBy(1000)
        assertFalse(out)
        compose.onNode(hasText("Log out") and hasAnyAncestor(isDialog())).performClick()
        compose.mainClock.advanceTimeBy(1000)
        assertTrue(out)
    }

    @OptIn(ExperimentalGlanceApi::class)
    @Test fun widget() {
        val context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("hoyostamp", 0).edit().putString("cookie", "x").commit() // no Keystore here to log in with
        val store = Store(context)
        (claimed + (Game.ZENLESS to Stamp(today(), Status.CAPTCHA)) - Game.PETIT_PLANET).forEach(store::save)
        val views = runBlocking { StampWidget().compose(context, size = DpSize(240.dp, 200.dp)) }
        val drawn = views.apply(context, AppWidgetHostView(context))
        ShadowLooper.idleMainLooper()
        drawn.measure(View.MeasureSpec.makeMeasureSpec(480, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY))
        drawn.layout(0, 0, 480, 400)
        val image = Bitmap.createBitmap(480, 400, Bitmap.Config.ARGB_8888)
        drawn.draw(Canvas(image))
        save("widget", image)
        assertTrue(drawn.findViewsWithText("4 of 5 claimed today"))
    }

    private fun View.findViewsWithText(text: String): Boolean =
        this is TextView && this.text.toString() == text || this is ViewGroup && children.any { it.findViewsWithText(text) }

    @Test fun setupCoversAllGames() {
        var left = false
        show("setup", emptyMap(), keepAlive = KeepAlive(false, false), actions = Actions(leaveSetup = { left = true }), setupSeen = false)
        compose.onNodeWithText("Genshin Impact").assertDoesNotExist()
        compose.onNodeWithText("Not now").performScrollTo().performClick()
        assertTrue(left)
    }

    @Test fun skippedSetupWaitsInTheMenu() {
        show("phone-setup-skipped", claimed, keepAlive = KeepAlive(notifications = true, unrestricted = false))
        compose.onNodeWithContentDescription("Menu, setup not finished").performClick()
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithText("Finish setup").performClick()
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithText("Open settings").assertIsDisplayed()
        compose.onNodeWithText("Allow notifications").assertDoesNotExist() // already done
        save("setup-half-done")
    }

    @Test fun finishedSetupLeavesNoTrace() {
        show("phone-setup-done", claimed, setupSeen = false)
        compose.onNodeWithText("Genshin Impact").assertIsDisplayed()
        compose.onNodeWithContentDescription("Menu").assertIsDisplayed()
    }

    @Test @Config(qualifiers = "w361dp-h399dp-420dpi") fun setupOnTheCoverScreen() = show("setup-flip7-cover", emptyMap(), keepAlive = KeepAlive(false, false), setupSeen = false)
    @Test @Config(qualifiers = "w690dp-h829dp-420dpi") fun setupOnAnOpenFold() = show("setup-fold5-open", emptyMap(), keepAlive = KeepAlive(false, false), setupSeen = false)

    @Test @Config(qualifiers = "w361dp-h399dp-420dpi") fun aboutOnTheCoverScreen() = about("about-flip7-cover")

    @Test @Config(qualifiers = "w690dp-h829dp-420dpi") fun aboutOnAnOpenFold() = about("about-fold5-open")

    private fun about(name: String) {
        show("$name-before", claimed)
        compose.onNodeWithContentDescription("Menu").performClick()
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithText("About HoyoStamp").performScrollTo().performClick()
        compose.mainClock.advanceTimeBy(3000)
        save(name)
    }

    @Test fun aboutOpensGithubAndReturnsToTheSameGame() {
        var link = ""
        show("phone-before-about", claimed, first = Game.ZENLESS, actions = Actions(openLink = { link = it }))
        compose.onNodeWithContentDescription("Menu").performClick()
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithText("About HoyoStamp").performClick()
        compose.mainClock.advanceTimeBy(3000)
        save("about")
        compose.onNodeWithText("See it on GitHub").performScrollTo().performClick()
        assertEquals(GITHUB, link)
        compose.onNodeWithContentDescription("Close").performClick()
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithText("See it on GitHub").assertDoesNotExist()
        compose.onNodeWithContentDescription("Menu").assertIsDisplayed()
    }

    @Test fun pausingKeepsTodaysClaim() {
        show("phone-paused-claimed", claimed, paused = true)
        compose.onNodeWithText("Primogem ×20 claimed today").assertIsDisplayed()
        compose.onNodeWithText("Paused for all games", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Resume all check-ins").assertIsDisplayed()
    }

    @Test fun pausedCanResume() {
        var paused = true
        show("phone-paused", emptyMap(), actions = Actions(setPaused = { paused = it }), paused = true)
        compose.onNodeWithText("Resume all check-ins").performClick()
        assertFalse(paused)
    }

    @Test fun claimedByHand() {
        show("phone-already", claimed.mapValues { it.value.copy(status = Status.ALREADY_CLAIMED) })
        compose.onNodeWithText("Primogem ×20 already claimed today").assertIsDisplayed()
    }

    @Test fun spinningTheStampStaysOnThePage() {
        show("phone-spin", claimed)
        val stamp = compose.onNodeWithText("Day 12")
        stamp.performTouchInput { swipe(percentOffset(0.9f, 0.3f), percentOffset(0.85f, 0.8f), 120) }
        compose.mainClock.advanceTimeBy(100)
        save("phone-spinning")
        compose.mainClock.advanceTimeBy(8000)
        save("phone-spun")
        compose.onNodeWithText("Genshin Impact").assertIsDisplayed()
        val (before, after) = listOf("phone-spinning", "phone-spun").map { File("build/screens/$it.png").readBytes() }
        assertFalse(before.contentEquals(after))
        stamp.assertIsDisplayed() // a spin is not a tap: the card stays hidden

        stamp.performTouchInput { swipeLeft() }
        compose.mainClock.advanceTimeBy(2000)
        compose.onNodeWithText("Honkai: Star Rail").assertIsDisplayed()
    }

    @Test fun tappingTheStampShowsTheCard() = card("card", days = 12)
    @Test fun fullCardEarnsTheSeal() = card("card-perfect", days = today().lengthOfMonth(), first = Game.ZENLESS)
    @Test @Config(qualifiers = "w361dp-h399dp-420dpi") fun cardFitsTheCoverScreen() = card("card-flip7-cover", days = 20)

    private fun card(name: String, days: Int, first: Game? = null) {
        show(name, claimed.mapValues { it.value.copy(days = days) }, first)
        compose.onNodeWithText("Day $days").performClick()
        compose.mainClock.advanceTimeBy(3000)
        compose.onNodeWithText("$days / ${today().lengthOfMonth()}").assertIsDisplayed()
        save(name)
    }

    @Test @Config(qualifiers = "w360dp-h640dp-port-xhdpi") fun bigText() {
        RuntimeEnvironment.setFontScale(2f)
        show("phone-bigtext", claimed + (Game.GENSHIN to Stamp(today(), Status.CAPTCHA)), keepAlive = KeepAlive(false, false))
    }

    // Galaxy Z Flip7 and Z Fold5, from their pixel sizes at 420 dpi.
    @Test @Config(qualifiers = "w361dp-h399dp-420dpi") fun flipCover() = show("flip7-cover", claimed, Game.STAR_RAIL)
    @Test @Config(qualifiers = "w411dp-h960dp-port-420dpi") fun flipOpen() = show("flip7-open", claimed, Game.STAR_RAIL)
    @Test @Config(qualifiers = "w411dp-h960dp-port-420dpi") fun flipHalfFolded() =
        show("flip7-half-folded", claimed, Game.STAR_RAIL, posture = hinge(Rect(0f, 1260f, 1080f, 1260f), vertical = false))
    @Test @Config(qualifiers = "w344dp-h882dp-port-420dpi") fun foldCover() = show("fold5-cover", claimed)
    @Test @Config(qualifiers = "w690dp-h829dp-420dpi") fun foldOpen() = show("fold5-open", claimed)
    @Test @Config(qualifiers = "w690dp-h829dp-420dpi") fun foldHalfFolded() =
        show("fold5-half-folded", claimed, posture = hinge(Rect(906f, 0f, 906f, 2176f), vertical = true))

    private fun hinge(bounds: Rect, vertical: Boolean) = Posture(
        isTabletop = !vertical,
        hingeList = listOf(HingeInfo(bounds, isFlat = false, isVertical = vertical, isSeparating = true, isOccluding = false)),
    )

    @Test @Config(qualifiers = "w780dp-h360dp-land-xhdpi") fun landscape() = show("landscape", claimed, Game.STAR_RAIL)
    @Test @Config(qualifiers = "w720dp-h800dp-xhdpi") fun foldable() = show("foldable", claimed + (Game.ZENLESS to Stamp(today(), Status.LOGIN)), keepAlive = KeepAlive(false, false))
    @Test @Config(qualifiers = "w1280dp-h800dp-land-xhdpi") fun laptop() = show("laptop", claimed, Game.THEMIS)
}

private const val PHONE = "w411dp-h891dp-port-xhdpi"
