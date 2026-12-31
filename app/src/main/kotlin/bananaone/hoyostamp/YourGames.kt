package bananaone.hoyostamp

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.animateBounds
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Puts the games in order, and switches single ones off. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun YourGames(state: Snapshot, arrange: (List<Game>, Set<Game>) -> Unit, leave: () -> Unit) = BrandPage(leave) {
    // Kept here as well, because a drag gesture outlives the state it started with.
    var order by remember { mutableStateOf(state.order) }
    var off by remember { mutableStateOf(state.off) }
    val stamps by rememberUpdatedState(state.stamps)
    // Games without a character are left out here too, unless that would leave nothing.
    val shown = { order.filter { stamps[it]?.status != Status.NOT_PLAYED }.ifEmpty { order } }
    val lastOne = shown().singleOrNull { it !in off }

    var dragged by remember { mutableStateOf<Game?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    var settling by remember { mutableStateOf<Job?>(null) }
    val heights = remember { mutableMapOf<Game, Int>() }
    val gap = with(LocalDensity.current) { 8.dp.toPx() }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    fun drag(by: Float) {
        val game = dragged ?: return
        offset += by
        val next = shown().run { getOrNull(indexOf(game) + sign(offset).toInt()) }?.takeIf { it != game } ?: return
        val step = (heights[next] ?: return) + gap
        if (abs(offset) > step / 2) {
            offset -= sign(offset) * step // it stays under the finger while its place changes
            order = order.move(game, next)
            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        }
    }
    fun drop() {
        arrange(order, off)
        settling = scope.launch {
            animate(offset, 0f, animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow)) { value, _ -> offset = value }
            dragged = null
        }
    }

    Text(
        stringResource(R.string.games_title), Modifier.rise(0).padding(top = 32.dp, bottom = 8.dp).semantics { heading() },
        textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineLargeEmphasized,
    )
    Text(
        stringResource(R.string.games_text), Modifier.rise(1).padding(bottom = 32.dp).widthIn(max = 480.dp),
        MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge.copy(lineBreak = LineBreak.Heading),
    )
    LookaheadScope {
        Column(Modifier.rise(2).widthIn(max = 480.dp).fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            for (game in shown()) key(game) {
                val held = game == dragged
                GameRow(
                    game, stamps[game], on = game !in off, canSwitch = game != lastOne, held = held,
                    // The held row follows the finger. The others glide out of its way.
                    modifier = Modifier.zIndex(if (held) 1f else 0f).onSizeChanged { heights[game] = it.height }
                        .then(if (held) Modifier.graphicsLayer { translationY = offset } else Modifier.animateBounds(this@LookaheadScope)),
                    handle = Modifier.pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragStart = {
                                settling?.cancel()
                                dragged = game
                                offset = 0f
                                haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                            },
                            onDragEnd = ::drop, onDragCancel = ::drop,
                        ) { change, by ->
                            change.consume()
                            drag(by)
                        }
                    },
                    neighbours = shown().run { getOrNull(indexOf(game) - 1) to getOrNull(indexOf(game) + 1) },
                    moveTo = {
                        order = order.move(game, it)
                        arrange(order, off)
                    },
                    switch = { on ->
                        haptics.performHapticFeedback(if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
                        off = if (on) off - game else off + game
                        arrange(order, off)
                    },
                )
            }
        }
    }
    AnimatedVisibility(lastOne != null) {
        Text(
            stringResource(R.string.games_last_one), Modifier.padding(top = 16.dp).widthIn(max = 480.dp),
            MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium.copy(lineBreak = LineBreak.Heading),
        )
    }
}

@Composable
private fun GameRow(
    game: Game, stamp: Stamp?, on: Boolean, canSwitch: Boolean, held: Boolean, modifier: Modifier, handle: Modifier, neighbours: Pair<Game?, Game?>, moveTo: (Game) -> Unit, switch: (Boolean) -> Unit,
) {
    val lift by animateFloatAsState(if (held) 1f else 0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow))
    val up = stringResource(R.string.games_move_up)
    val down = stringResource(R.string.games_move_down)
    Surface(
        modifier.fillMaxWidth().graphicsLayer {
            scaleX = 1 + 0.03f * lift
            scaleY = 1 + 0.03f * lift
        },
        RoundedCornerShape(24.dp), if (held) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(handle.testTag("move ${game.name}").size(48.dp, 72.dp), Alignment.Center) { // screen readers use the actions below instead
                Icon(painterResource(R.drawable.ic_drag), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(
                Modifier.weight(1f).toggleable(on, enabled = canSwitch, role = Role.Switch, onValueChange = switch)
                    .semantics {
                        customActions = listOfNotNull(
                            neighbours.first?.let { CustomAccessibilityAction(up) { moveTo(it); true } },
                            neighbours.second?.let { CustomAccessibilityAction(down) { moveTo(it); true } },
                        )
                    }
                    .sizeIn(minHeight = 72.dp).padding(top = 12.dp, end = 16.dp, bottom = 12.dp),
                Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
            ) {
                Crossfade(on) { Badge(game, stamp.takeIf { _ -> it }, paused = !it, size = 40) }
                Column(Modifier.weight(1f).animateContentSize()) {
                    Text(game.title, style = MaterialTheme.typography.titleMedium)
                    if (!on) Text(stringResource(R.string.games_off), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
                Switch(on, null, enabled = canSwitch, colors = SwitchDefaults.colors(disabledCheckedTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)))
            }
        }
    }
}
