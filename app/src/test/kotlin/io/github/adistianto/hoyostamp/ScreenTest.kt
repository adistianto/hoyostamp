package io.github.adistianto.hoyostamp

import android.graphics.Bitmap
import androidx.compose.material3.adaptive.HingeInfo
import androidx.compose.material3.adaptive.Posture
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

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

    private fun show(name: String, stamps: Map<Game, Stamp>, first: Game? = null, keepAlive: KeepAlive = KeepAlive(), actions: Actions = Actions(), loggedIn: Boolean = true, posture: Posture = Posture(), paused: Boolean = false) {
        // A game shows first when those before it are not played.
        val shown = stamps.mapValues { (g, s) -> if (first != null && g < first) s.copy(status = Status.NOT_PLAYED) else s }
        compose.mainClock.autoAdvance = false
        compose.setContent { HoyoStamp(Snapshot(loggedIn, shown, paused = paused), false, keepAlive, actions, posture) }
        compose.mainClock.advanceTimeBy(4000)
        save(name)
    }

    private fun save(name: String) {
        val file = File("build/screens/$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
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
        compose.onNodeWithText("Open HoYoLAB").performScrollTo().performClick()
        assertTrue(opened)
    }

    @Test fun pausedCanResume() {
        var paused = true
        show("phone-paused", emptyMap(), actions = Actions(setPaused = { paused = it }), paused = true)
        compose.onNodeWithText("Resume check-ins").performClick()
        assertFalse(paused)
    }

    @Test fun claimedByHand() {
        show("phone-already", claimed.mapValues { it.value.copy(status = Status.ALREADY_CLAIMED) })
        compose.onNodeWithText("Primogem ×20, already claimed. Nice one!").assertIsDisplayed()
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
