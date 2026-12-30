package io.github.adistianto.hoyostamp

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.toPath
import java.time.LocalDate
import java.time.format.TextStyle.FULL_STANDALONE
import kotlin.math.min

private val sealRed = Color(0xFFD7332B)

/**
 * This month as a paper stamp card. HoYoLAB counts claimed days instead of dates, so stamps fill the slots in order
 * and a missed day leaves an empty slot at the end. A full card earns a perfect attendance seal.
 */
@Composable
fun StampCard(game: Game, date: LocalDate, days: Int, modifier: Modifier = Modifier) {
    val slots = date.lengthOfMonth()
    val colors = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer(slots + 1)
    val shape = remember(game) { game.world.shape.toPath().asComposePath() }
    Surface(modifier, RoundedCornerShape(20.dp), colors.surface, shadowElevation = 6.dp) {
        Column(Modifier.padding(20.dp), Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Text(date.month.getDisplayName(FULL_STANDALONE, LocalConfiguration.current.locales[0]), style = MaterialTheme.typography.titleMediumEmphasized)
                Text(stringResource(R.string.card_count, days, slots), style = MaterialTheme.typography.titleMedium)
            }
            val perfect = stringResource(R.string.perfect_month)
            Canvas(Modifier.fillMaxSize().semantics { if (days >= slots) contentDescription = perfect }) {
                val cell = Size(size.width / 7, size.height / 5)
                val r = min(cell.width, cell.height) * 0.44f
                for (slot in 0 until slots) {
                    val center = Offset((slot % 7 + 0.5f) * cell.width, (slot / 7 + 0.5f) * cell.height)
                    if (slot < days) {
                        // Pressed by hand: each stamp is a little crooked and inked a little differently.
                        val wobble = (slot * 37 % 11 - 5) / 5f
                        rotate(wobble * 14, center) {
                            translate(center.x - r, center.y - r) {
                                scale(r * 2, r * 2, Offset.Zero) { drawPath(shape, colors.primary, 0.9f + wobble * 0.1f) }
                            }
                        }
                    } else {
                        drawCircle(colors.onSurfaceVariant, r * 0.86f, center, 0.5f, Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))))
                        val style = TextStyle(colors.onSurfaceVariant, (r * 0.75f).toSp())
                        drawCentered(measurer.measure("${slot + 1}", style), center)
                    }
                }
                if (days >= slots) {
                    val center = Offset(size.width * 0.72f, size.height * 0.62f)
                    val seal = measurer.measure(PERFECT_ATTENDANCE, TextStyle(sealRed, 26.sp, FontWeight.Black))
                    val radius = seal.size.width * 0.68f
                    rotate(-14f, center) {
                        drawCircle(colors.surface, radius, center, 0.92f)
                        drawCircle(sealRed, radius, center, style = Stroke(4.dp.toPx()))
                        drawCentered(seal, center)
                    }
                }
            }
        }
    }
}

/** 皆勤賞, the prize Japanese schools give for never missing a day. */
private const val PERFECT_ATTENDANCE = "皆勤賞"

private fun DrawScope.drawCentered(text: TextLayoutResult, center: Offset) =
    drawText(text, topLeft = center - Offset(text.size.width / 2f, text.size.height / 2f))
