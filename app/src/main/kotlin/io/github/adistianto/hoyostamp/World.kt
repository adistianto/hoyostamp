package io.github.adistianto.hoyostamp

import androidx.annotation.ArrayRes
import androidx.annotation.DrawableRes
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * The look of one game: original art that evokes its world, using none of its assets.
 * [scene] draws one frame. Its time runs 0..1 and wraps, so every motion must complete whole cycles.
 */
class World(
    val light: Boolean,
    val colors: ColorScheme,
    val shape: RoundedPolygon,
    val type: Typography,
    /** A check in the same voice as [type]. */
    @DrawableRes val check: Int,
    @ArrayRes val cheers: Int,
    val scene: DrawScope.(Float) -> Unit,
)

private fun world(
    light: Boolean, primary: Long, onPrimary: Long, surface: Long, onSurface: Long, shape: RoundedPolygon, type: Typography, @DrawableRes check: Int, @ArrayRes cheers: Int,
    scene: DrawScope.(Float) -> Unit,
) = World(light, scheme(light, primary, onPrimary, surface, onSurface), shape, type, check, cheers, scene)

private fun scheme(light: Boolean, primary: Long, onPrimary: Long, surface: Long, onSurface: Long): ColorScheme {
    val p = Color(primary)
    val s = Color(surface)
    val on = Color(onSurface)
    val base = if (light) lightColorScheme() else darkColorScheme()
    val raised = lerp(s, p, 0.12f)
    return base.copy(
        primary = p, onPrimary = Color(onPrimary), primaryContainer = lerp(s, p, 0.3f), onPrimaryContainer = on,
        secondaryContainer = lerp(s, p, 0.25f), onSecondaryContainer = on,
        background = s, onBackground = on, surface = s, onSurface = on, onSurfaceVariant = lerp(on, s, 0.2f),
        surfaceContainerLow = raised, surfaceContainer = raised, surfaceContainerHigh = raised, surfaceContainerHighest = raised,
    )
}

/** One font, six voices: Google Sans Flex can change its weight, width and roundness. Body text stays in the phone's own font. */
@OptIn(ExperimentalTextApi::class)
private fun voice(weight: Int, width: Int = 100, roundness: Int = 0): Typography {
    val fontWeight = FontWeight(weight)
    val settings = FontVariation.Settings(
        FontVariation.weight(weight), FontVariation.width(width.toFloat()), FontVariation.Setting("ROND", roundness.toFloat()),
    )
    val family = FontFamily(Font(R.font.google_sans_flex, fontWeight, variationSettings = settings))
    fun TextStyle.voiced() = copy(fontFamily = family, fontWeight = fontWeight)
    val base = Typography()
    return base.copy(
        headlineLargeEmphasized = base.headlineLargeEmphasized.voiced(),
        headlineSmallEmphasized = base.headlineSmallEmphasized.voiced(),
        titleLargeEmphasized = base.titleLargeEmphasized.voiced(),
        titleMediumEmphasized = base.titleMediumEmphasized.voiced(),
    )
}

/** HoyoStamp's own look, from its icon, for what concerns every game at once. */
val brandColors = scheme(false, 0xFFFFC36B, 0xFF1A1747, 0xFF1A1747, 0xFFF3F1FF)
val brandType = voice(weight = 700, roundness = 60)

private val worlds = mapOf(
    Game.GENSHIN to world(true, 0xFF1F6F78, 0xFFFFFFFF, 0xFFFFF8E7, 0xFF23312F, MaterialShapes.Clover4Leaf, voice(weight = 600, roundness = 60), R.drawable.ic_check_genshin, R.array.cheers_genshin, DrawScope::windyHills),
    Game.STAR_RAIL to world(false, 0xFFE8C98A, 0xFF2A1D05, 0xFF14143A, 0xFFF0EDFF, MaterialShapes.SoftBurst, voice(weight = 500, width = 120), R.drawable.ic_check_star_rail, R.array.cheers_star_rail, DrawScope::starRails),
    Game.ZENLESS to world(false, 0xFFD6F500, 0xFF161A00, 0xFF161616, 0xFFF5F5F0, MaterialShapes.Gem, voice(weight = 900, width = 122), R.drawable.ic_check_zenless, R.array.cheers_zenless, DrawScope::retroScreen),
    Game.HONKAI_3RD to world(false, 0xFF7DE3FF, 0xFF00303D, 0xFF0C1C3D, 0xFFEAF6FF, MaterialShapes.Cookie6Sided, voice(weight = 700, width = 80), R.drawable.ic_check_honkai_3rd, R.array.cheers_honkai_3rd, DrawScope::hexSky),
    Game.THEMIS to world(false, 0xFFF6B7C1, 0xFF3D1220, 0xFF241F3A, 0xFFFBF1E6, MaterialShapes.Sunny, voice(weight = 400, width = 90), R.drawable.ic_check_themis, R.array.cheers_themis, DrawScope::decoCity),
    Game.PETIT_PLANET to world(true, 0xFF7A4A9E, 0xFFFFFFFF, 0xFFFFF6EC, 0xFF3A2C45, MaterialShapes.Cookie9Sided, voice(weight = 800, width = 105, roundness = 100), R.drawable.ic_check_petit_planet, R.array.cheers_petit_planet, DrawScope::tinyPlanet),
)
val Game.world get() = worlds.getValue(this)

private const val TAU = 2 * PI.toFloat()
private fun wave(x: Float) = sin(x * TAU)

/** Fixed random points; [speed] is a whole number so drifting particles wrap cleanly. */
private class Speck(val x: Float, val y: Float, val size: Float, val phase: Float, val speed: Int)
private val specks = Random(7).run { List(80) { Speck(nextFloat(), nextFloat(), 0.4f + nextFloat() * 0.6f, nextFloat(), nextInt(1, 4)) } }

private fun DrawScope.sky(vararg colors: Long) = drawRect(Brush.verticalGradient(colors.map { Color(it) }))

private fun DrawScope.glow(color: Color, center: Offset, radius: Float) =
    drawCircle(Brush.radialGradient(listOf(color, color.copy(alpha = 0f)), center, radius), radius, center)

private fun DrawScope.windyHills(t: Float) {
    sky(0xFF4FA9D8, 0xFFA9DDE3, 0xFFFFE8B5)
    glow(Color(0xCCFFF6D0), Offset(size.width * 0.75f, size.height * 0.2f), size.minDimension * 0.5f)
    listOf(Color(0xFF8CC9B5), Color(0xFF5FAE93), Color(0xFF3B8C78)).forEachIndexed { i, color ->
        val hill = Path().apply {
            moveTo(0f, size.height)
            for (step in 0..40) {
                val x = step / 40f
                val y = 0.5f + i * 0.07f + 0.045f * wave(x * (0.8f + i * 0.35f) + i * 0.37f) + 0.004f * wave(x * 3 + t * 6)
                lineTo(x * size.width, y * size.height)
            }
            lineTo(size.width, size.height)
        }
        drawPath(hill, color)
    }
    specks.take(30).forEach { // dandelion seeds on the wind
        val x = (it.x + t * it.speed) % 1f * 1.1f - 0.05f
        val at = Offset(x * size.width, (it.y * 0.6f + 0.03f * wave(t * 5 + it.phase)) * size.height)
        val r = 3.dp.toPx() * it.size
        drawLine(Color(0xAAFFFFFF), at, at + Offset(-r * 1.5f, r * 4), 1.dp.toPx())
        drawCircle(Color(0xEEFFFFFF), r, at)
    }
}

private fun DrawScope.starRails(t: Float) {
    sky(0xFF070A24, 0xFF23205C, 0xFF6A4595)
    specks.forEach {
        val alpha = 0.55f + 0.45f * wave(t * 4 * it.speed + it.phase)
        drawCircle(Color.White.copy(alpha = alpha), 1.6.dp.toPx() * it.size, Offset(it.x * size.width, it.y * size.height * 0.8f))
    }
    val planet = Offset(size.width * 0.8f, size.height * 0.16f)
    val r = size.minDimension * 0.11f
    drawCircle(Brush.linearGradient(listOf(Color(0xFFFFD9A0), Color(0xFFB0569A)), planet - Offset(r, r), planet + Offset(r, r)), r, planet)
    rotate(-20f, planet) {
        drawOval(Color(0xAAFFE9C7), planet - Offset(r * 1.8f, r * 0.35f), Size(r * 3.6f, r * 0.7f), style = Stroke(2.dp.toPx()))
    }
    // A railway sweeping out of the distance, with sleepers and light running along it.
    fun rail(offset: Float) = Path().apply {
        moveTo(-0.1f * size.width, size.height * (0.66f + offset))
        quadraticTo(size.width * 0.6f, size.height * (0.64f + offset), size.width * 1.1f, size.height * (0.3f + offset * 0.3f))
    }
    val gap = 18.dp.toPx()
    drawPath(rail(0.02f), Color(0x66E8C98A), style = Stroke(26.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(gap * 0.25f, gap * 0.75f), -t * 60 * gap)))
    drawPath(rail(0f), Color(0xFFE8C98A), style = Stroke(2.5.dp.toPx()))
    drawPath(rail(0.04f), Color(0xFFE8C98A), style = Stroke(2.5.dp.toPx()))
    val lap = size.width + size.height
    drawPath(rail(0.02f), Color(0xFFFFF7DC), style = Stroke(7.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(lap * 0.12f, lap * 0.88f), -t * 5 * lap)))
}

private fun DrawScope.retroScreen(t: Float) {
    sky(0xFF101010, 0xFF242424)
    val stripe = 46.dp.toPx()
    rotate(-18f) { // hazard tape sliding in opposite directions
        listOf(0.2f to 1, 0.62f to -1).forEach { (y, direction) ->
            val top = y * size.height
            drawRect(Color(0xFFD6F500), Offset(-size.width, top), Size(size.width * 3, stripe))
            val shift = (t * 20 % 1f) * stripe * direction
            for (i in 0..(size.width * 3 / stripe).toInt()) {
                val x = -size.width + i * stripe + shift
                drawPath(
                    Path().apply {
                        moveTo(x, top); lineTo(x + stripe / 2, top); lineTo(x, top + stripe); lineTo(x - stripe / 2, top + stripe); close()
                    },
                    Color(0xFF101010),
                )
            }
        }
    }
    val dot = 14.dp.toPx() // halftone corner
    for (row in 0..14) for (col in 0..14 - row) {
        drawCircle(Color(0xFFFF5A36), dot * 0.42f * (1 - (row + col) / 15f), Offset(col * dot, row * dot))
    }
    val line = 4.dp.toPx() // scan lines and a rolling bar, like an old TV
    for (i in 0..(size.height / line).toInt()) drawRect(Color(0x22000000), Offset(0f, i * line), Size(size.width, line / 2))
    drawRect(Color(0x14FFFFFF), Offset(0f, (t * 8 % 1f * 1.2f - 0.2f) * size.height), Size(size.width, size.height * 0.2f))
}

private fun DrawScope.hexSky(t: Float) {
    sky(0xFF081530, 0xFF1C4E94, 0xFF69C4EE)
    glow(Color(0x88FF9AD5), Offset(size.width * 0.2f, size.height * 0.5f), size.minDimension * 0.7f)
    val r = 44.dp.toPx()
    val w = r * 1.732f
    val hex = Path()
    for (row in 0..(size.height / (r * 1.5f)).toInt() + 1) for (col in 0..(size.width / w).toInt() + 1) {
        val center = Offset(col * w + if (row % 2 == 0) 0f else w / 2, row * r * 1.5f)
        val pulse = 0.5f + 0.5f * wave(t * 6 - row * 0.09f - col * 0.13f)
        hex.rewind()
        for (k in 0..5) {
            val a = TAU * (k + 0.5f) / 6
            val p = center + Offset(cos(a), sin(a)) * (r * 0.94f)
            if (k == 0) hex.moveTo(p.x, p.y) else hex.lineTo(p.x, p.y)
        }
        hex.close()
        drawPath(hex, Color(0xFF9BE8FF).copy(alpha = 0.05f + 0.22f * pulse * pulse), style = Stroke(1.5.dp.toPx()))
    }
    specks.take(26).forEach { // shards of light rising
        val y = 1.1f - (it.y + t * it.speed) % 1f * 1.2f
        val s = 9.dp.toPx() * it.size
        val c = Offset((it.x + 0.02f * wave(t * 3 + it.phase)) * size.width, y * size.height)
        drawPath(
            Path().apply { moveTo(c.x, c.y - s * 1.8f); lineTo(c.x + s * 0.6f, c.y); lineTo(c.x, c.y + s * 1.8f); lineTo(c.x - s * 0.6f, c.y); close() },
            Color(if (it.phase > 0.6f) 0xCCFFB3E0 else 0xCCDDF7FF),
        )
    }
}

private fun DrawScope.decoCity(t: Float) {
    sky(0xFF1B1A3A, 0xFF5A3D66, 0xFFD08A6E)
    val sun = Offset(size.width / 2, size.height * 0.56f)
    val reach = size.width + size.height
    for (i in 0 until 24) { // art deco sunburst, turning by whole rays
        val a = TAU * (i + t * 4) / 24
        val b = a + TAU / 48
        drawPath(
            Path().apply { moveTo(sun.x, sun.y); lineTo(sun.x + cos(a) * reach, sun.y + sin(a) * reach); lineTo(sun.x + cos(b) * reach, sun.y + sin(b) * reach); close() },
            Color(0x1FF0C987),
        )
    }
    val towers = 11
    val w = size.width / towers
    for (i in 0 until towers) {
        val s = specks[i]
        val top = size.height * (0.52f - 0.16f * s.y)
        drawRect(Color(0xFF16122B), Offset(i * w, top), Size(w * 0.94f, size.height))
        drawRect(Color(0xFF16122B), Offset(i * w + w * 0.3f, top - w * 0.4f), Size(w * 0.34f, w * 0.4f))
        for (row in 0..13) for (col in 0..2) {
            val lit = specks[(i * 7 + row * 3 + col * 11) % specks.size].phase
            if (lit > 0.5f) {
                val glow = 0.5f + 0.4f * wave(t * 3 + lit * 7)
                drawRect(Color(0xFFF0C987).copy(alpha = glow), Offset(i * w + w * (0.16f + col * 0.24f), top + w * (0.25f + row * 0.36f)), Size(w * 0.13f, w * 0.19f))
            }
        }
    }
    specks.take(22).forEach { // petals
        val y = (it.y + t * it.speed) % 1f * 1.1f - 0.05f
        val c = Offset((it.x + 0.05f * wave(t * 4 + it.phase)) * size.width, y * size.height)
        val s = 7.dp.toPx() * it.size
        rotate(360 * (t * it.speed + it.phase), c) { drawOval(Color(0xCCF6B7C1), c - Offset(s, s / 2), Size(s * 2, s)) }
    }
}

private fun DrawScope.tinyPlanet(t: Float) {
    sky(0xFF9ED8F5, 0xFFD9ECF7, 0xFFFFE9D2)
    specks.take(24).forEach {
        val s = 5.dp.toPx() * it.size * (0.7f + 0.3f * wave(t * 6 + it.phase))
        val c = Offset(it.x * size.width, it.y * size.height * 0.5f)
        drawLine(Color.White, c - Offset(s, 0f), c + Offset(s, 0f), 2.dp.toPx(), StrokeCap.Round)
        drawLine(Color.White, c - Offset(0f, s), c + Offset(0f, s), 2.dp.toPx(), StrokeCap.Round)
    }
    val r = size.minDimension * 0.62f
    val c = Offset(size.width / 2, size.height * 0.52f + r)
    rotate(360 * t, c) {
        val u = r * 0.1f
        for (i in 0 until 18) rotate(i * 20f, c) {
            val ground = c.y - r
            when (i % 3) {
                0 -> { // tree
                    drawRect(Color(0xFF9A6B4F), Offset(c.x - u * 0.12f, ground - u), Size(u * 0.24f, u * 1.1f))
                    drawCircle(Color(if (i % 2 == 0) 0xFFF59DB5 else 0xFF6CBF84), u * 0.62f, Offset(c.x, ground - u * 1.4f))
                }
                1 -> { // house
                    drawRoundRect(Color(0xFFFFF6EC), Offset(c.x - u * 0.5f, ground - u * 0.8f), Size(u, u), CornerRadius(u * 0.1f))
                    drawPath(Path().apply { moveTo(c.x - u * 0.7f, ground - u * 0.75f); lineTo(c.x, ground - u * 1.4f); lineTo(c.x + u * 0.7f, ground - u * 0.75f); close() }, Color(0xFFE8795A))
                    drawRect(Color(0xFF7A4A9E), Offset(c.x - u * 0.13f, ground - u * 0.42f), Size(u * 0.26f, u * 0.5f))
                }
                else -> drawCircle(Color(0xFFFFD36E), u * 0.16f, Offset(c.x, ground - u * 0.1f)) // flower
            }
        }
        drawCircle(Brush.radialGradient(listOf(Color(0xFF6CBF84), Color(0xFF9ADBA0)), c, r), r, c)
    }
    rotate(-360 * t, c) {
        for (i in 0 until 5) rotate(i * 72f, c) { // clouds circle the other way
            val y = c.y - r * 1.42f
            listOf(-0.09f to 0.045f, 0f to 0.065f, 0.09f to 0.045f).forEach { (dx, s) -> drawCircle(Color(0xE6FFFFFF), r * s, Offset(c.x + dx * r, y)) }
        }
    }
}
