package bananaone.hoyostamp

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

const val GITHUB = "https://github.com/adistianto/hoyostamp"
const val LATEST_RELEASE = "$GITHUB/releases/latest"

/** Who made this, what happens to the login, and where to find the project. */
@Composable
fun About(openLink: (String) -> Unit, leave: () -> Unit) = BrandPage(leave) {
    BrandMark(Modifier.rise(0).size(184.dp))
    Text(
        stringResource(R.string.app_name), Modifier.rise(1).padding(top = 24.dp).semantics { heading() },
        style = MaterialTheme.typography.headlineLargeEmphasized,
    )
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    Text(
        stringResource(R.string.about_version, version), Modifier.rise(1).padding(top = 8.dp, bottom = 32.dp),
        MaterialTheme.colorScheme.onSurfaceVariant,
    )
    BrandCard(R.string.about_quest_title, R.string.about_quest, Modifier.rise(2)) {
        Button({ openLink(GITHUB) }, Modifier.padding(top = 16.dp).fillMaxWidth().sizeIn(minHeight = 48.dp)) { Text(stringResource(R.string.about_github)) }
    }
    BrandCard(R.string.about_login_title, R.string.about_login, Modifier.rise(3).padding(top = 16.dp))
    TextButton({ openLink("$GITHUB/issues") }, Modifier.rise(4).padding(top = 16.dp)) { Text(stringResource(R.string.about_problem)) }
    Text(
        stringResource(R.string.about_unofficial), Modifier.rise(5).padding(top = 16.dp).widthIn(max = 400.dp), MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall.copy(lineBreak = LineBreak.Heading),
    )
}

/** A page about the whole app. It has HoyoStamp's own look, so it does not seem to be about one game. */
@Composable
fun BrandPage(leave: () -> Unit, showClose: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    BackHandler(onBack = leave)
    StatusBarIcons(light = false)
    MaterialExpressiveTheme(brandColors, MotionScheme.expressive(), typography = brandType) {
        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).safeDrawingPadding().padding(24.dp),
                Arrangement.Center, Alignment.CenterHorizontally, content,
            )
            if (showClose) Box(Modifier.safeDrawingPadding().padding(8.dp)) {
                IconButton(leave) { Icon(painterResource(R.drawable.ic_close), stringResource(R.string.close)) }
            }
        }
    }
}

@Composable
fun BrandCard(@StringRes title: Int, @StringRes text: Int?, modifier: Modifier = Modifier, icon: @Composable () -> Unit = {}, actions: @Composable ColumnScope.() -> Unit = {}) =
    Surface(modifier.widthIn(max = 480.dp).fillMaxWidth(), RoundedCornerShape(24.dp), MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.animateContentSize().padding(24.dp), Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                icon()
                Text(stringResource(title), style = MaterialTheme.typography.titleMediumEmphasized)
            }
            if (text != null) Text(stringResource(text), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium.copy(lineBreak = LineBreak.Paragraph))
            actions()
        }
    }

/** Floats up into place when the page opens, one [order] after another. */
@Composable
fun Modifier.rise(order: Int): Modifier {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(500, order * 80, EaseOutCubic)) }
    return graphicsLayer {
        alpha = shown.value
        translationY = (1 - shown.value) * 40.dp.toPx()
    }
}

/** The app icon, alive: it lands like a stamp, then the gem pops in. Tap to stamp it again, or spin the seals. */
@Composable
private fun BrandMark(modifier: Modifier) {
    var stamped by remember { mutableIntStateOf(0) }
    val haptics = LocalHapticFeedback.current
    val seal = remember { Animatable(1.4f) }
    val gem = remember { Animatable(0f) }
    LaunchedEffect(stamped) {
        gem.snapTo(0f)
        seal.snapTo(1.4f)
        seal.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow))
    }
    LaunchedEffect(stamped) { gem.animateTo(1f, tween(600, 350, { t -> 1 + 2.7f * (t - 1) * (t - 1) * (t - 1) + 1.7f * (t - 1) * (t - 1) })) }
    val spin = remember { Animatable(0f) }
    val surface = MaterialTheme.colorScheme.surface
    Canvas(
        modifier.clearAndSetSemantics { }.spinnable(spin).clickable(null, indication = null) {
            stamped++
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        },
    ) {
        // Drawn on the icon's own grid: 54 units across, with the middle at 0,0.
        withTransform({
            translate(size.width / 2, size.height / 2)
            scale(size.minDimension / 54, size.minDimension / 54, Offset.Zero)
        }) {
            scale(seal.value, Offset.Zero) {
                // Only the shapes turn. Their light keeps coming from the top left.
                drawPath(sealBack.turned(-spin.value), light(Color(0xFFFF8FC0), Color(0xFF8A45F5)))
                drawPath(sealFront.turned(spin.value + 22.5f), light(Color(0xFFFFDB6E), Color(0xFFFF6B55)))
                drawPath(checkMark, Color.White, style = Stroke(6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            withTransform({
                translate(17.6f, -17.6f)
                rotate((1 - gem.value) * 90, Offset.Zero)
                scale(gem.value.coerceAtLeast(0f), gem.value.coerceAtLeast(0f), Offset.Zero)
            }) {
                drawPath(polygon(gemPoints), surface, style = Stroke(3.6f, join = StrokeJoin.Round))
                gemPoints.forEachIndexed { i, point -> drawPath(polygon(listOf(Offset.Zero, point, gemPoints[(i + 1) % 8])), gemFacets[i]) }
            }
        }
    }
}

private fun light(from: Color, to: Color) = Brush.linearGradient(listOf(from, to), Offset(-20f, -20f), Offset(20f, 20f))

private fun Path.turned(degrees: Float) = Path().also { it.addPath(this) }.apply { transform(Matrix().apply { rotateZ(degrees) }) }

private fun polygon(points: List<Offset>) = Path().apply {
    points.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
    close()
}

/** Eight soft petals around the middle. */
private fun petals(radius: Float) = polygon(
    List(180) {
        val turn = it * PI.toFloat() / 90
        val r = radius + 2 * cos(8 * turn)
        Offset(r * sin(turn), -r * cos(turn))
    },
)

private val sealFront = petals(24f)
private val sealBack = petals(25f)
private val checkMark = Path().apply {
    moveTo(-9.5f, 1.2f)
    relativeLineTo(6.2f, 6.2f)
    relativeLineTo(11.8f, -12.8f)
}
private val gemPoints = listOf(0f to -9.7f, 2.8f to -2.8f, 9.7f to 0f, 2.8f to 2.8f, 0f to 9.7f, -2.8f to 2.8f, -9.7f to 0f, -2.8f to -2.8f).map { (x, y) -> Offset(x, y) }
private val gemFacets = listOf(0xFFDDE4FF, 0xFFC6D3FF, 0xFFA3BAFF, 0xFFA9C4FF, 0xFFC3D3FF, 0xFFEDF1FF, 0xFFFFFFFF, 0xFFFFFFFF).map { Color(it) }
