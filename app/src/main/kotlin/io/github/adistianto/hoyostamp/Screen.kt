package io.github.adistianto.hoyostamp

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.adaptive.Posture
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker1D
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.center
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toOffset
import androidx.core.view.WindowCompat
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.toPath
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class Actions(
    /** Opens HoYoLAB's website inside the app, to log in or solve a CAPTCHA. */
    val logIn: () -> Unit = {},
    /** Opens the official app or website, outside this app. */
    val visitHoyolab: () -> Unit = {},
    val setRewardNews: (Boolean) -> Unit = {},
    val setPaused: (Boolean) -> Unit = {},
    val tryAgain: () -> Unit = {},
    val allowNotifications: () -> Unit = {},
    val stayAwake: () -> Unit = {},
    /** Null when the home screen cannot add widgets for the user. */
    val addWidget: (() -> Unit)? = {},
    val logOut: () -> Unit = {},
)

data class KeepAlive(val notifications: Boolean = true, val unrestricted: Boolean = true)

@Composable
fun HoyoStampTheme(game: Game, content: @Composable () -> Unit) =
    MaterialExpressiveTheme(colorScheme = game.world.colors, typography = game.world.type, motionScheme = MotionScheme.expressive(), content = content)

@Composable
fun HoyoStamp(
    state: Snapshot, running: Boolean, keepAlive: KeepAlive, actions: Actions, posture: Posture = currentWindowAdaptiveInfoV2().windowPosture,
) {
    if (!state.loggedIn) return Welcome(actions.logIn)

    // Games without a character are hidden. They are asked about daily, so a new one appears by itself.
    val games = Game.entries.filter { state.stamps[it]?.status != Status.NOT_PLAYED }.ifEmpty { Game.entries }
    var selected by rememberSaveable { mutableStateOf(games.firstOrNull { state.stamps[it]?.needsYou == true } ?: games.first()) }
    if (selected !in games) selected = games.first()
    StatusBarIcons(selected)

    val density = LocalDensity.current
    val hinge = posture.hingeList.firstOrNull { it.isSeparating }
    // Half folded like a tiny laptop: the scene stands up in the top half and the words lie in the bottom half.
    val foldAt = hinge?.takeIf { !it.isVertical }?.let { with(density) { it.bounds.top.toDp() } }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth < 600.dp) {
            val pager = rememberPagerState(games.indexOf(selected)) { games.size }
            val scope = rememberCoroutineScope()
            LaunchedEffect(pager.currentPage, games) { games.getOrNull(pager.currentPage)?.let { selected = it } }
            HorizontalPager(pager, Modifier.fillMaxSize(), key = { games[it] }) { page ->
                HoyoStampTheme(games[page]) {
                    GamePage(games[page], state.stamps[games[page]], running, state.paused, page == pager.settledPage, foldAt, actions) { if (page == 0) KeepRunning(keepAlive, actions) }
                }
            }
            HoyoStampTheme(selected) {
                Row(Modifier.statusBarsPadding().padding(horizontal = 8.dp).fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Row(Modifier.weight(1f)) { games.forEach { game -> Dot(game, state.stamps[game], state.paused, game == selected, Modifier.weight(1f, fill = false)) { scope.launch { pager.animateScrollToPage(games.indexOf(game)) } } } }
                    Menu(state, actions)
                }
            }
        } else {
            // Half folded like a book: the panes meet at the hinge.
            val spine = hinge?.takeIf { it.isVertical }?.bounds
            val listWidth = with(density) { spine?.left?.toDp() } ?: (maxWidth * 0.36f).coerceIn(248.dp, 360.dp)
            val gap = with(density) { spine?.width?.toDp() } ?: 0.dp
            HoyoStampTheme(selected) {
                Row(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface), Arrangement.spacedBy(gap)) {
                    GameList(Modifier.width(listWidth), games, state, selected, { selected = it }, keepAlive, actions)
                    Crossfade(selected, Modifier.weight(1f)) { game ->
                        HoyoStampTheme(game) { GamePage(game, state.stamps[game], running, state.paused, game == selected, foldAt, actions) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Welcome(logIn: () -> Unit) {
    var index by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(5000)
            index = (index + 1) % Game.entries.size
        }
    }
    val game = Game.entries[index]
    StatusBarIcons(game)
    Crossfade(game, animationSpec = tween(900)) { shown -> HoyoStampTheme(shown) { Scene(shown, true) } }
    HoyoStampTheme(game) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth().statusBarsPadding().padding(24.dp), Alignment.Center) { StampMark(game, R.drawable.ic_check) }
            Sheet {
                Text(stringResource(R.string.welcome_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLargeEmphasized)
                Text(stringResource(R.string.welcome_text))
                Button(logIn, Modifier.fillMaxWidth().sizeIn(minHeight = 56.dp)) { Text(stringResource(R.string.log_in), style = MaterialTheme.typography.titleMedium) }
                Text(
                    stringResource(R.string.welcome_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun GamePage(game: Game, stamp: Stamp?, running: Boolean, paused: Boolean, active: Boolean, foldAt: Dp?, actions: Actions, extra: @Composable () -> Unit = {}) {
    val current = stamp?.takeIf { it.date == today() }
    val claimed = current?.claimed == true
    val checking = running && current?.done != true
    Box(Modifier.fillMaxSize()) {
        Scene(game, active)
        val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 56.dp
        Column(Modifier.fillMaxSize().padding(top = top)) { // clear of the dots, even when large text fills the sheet
            BoxWithConstraints((if (foldAt != null) Modifier.height(foldAt - top) else Modifier.weight(1f)).fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 24.dp), Alignment.Center) {
                when {
                    maxHeight < 96.dp -> {} // no room for a stamp beside very large text
                    checking -> LoadingIndicator(Modifier.size(140.dp))
                    current != null && claimed && current.days > 0 -> FlippingStamp(game, current)
                    else -> StampMark(game, current.icon(paused))
                }
            }
            Sheet(if (foldAt != null) Modifier.weight(1f) else Modifier) {
                Text(game.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLargeEmphasized)
                Text(
                    when {
                        checking -> stringResource(R.string.checking_in)
                        paused && !claimed -> stringResource(R.string.paused)
                        current == null -> stringResource(R.string.waiting_today)
                        !claimed -> current.problem(LocalResources.current)
                        current.status == Status.ALREADY_CLAIMED && current.reward.isEmpty() -> stringResource(R.string.already_claimed)
                        current.status == Status.ALREADY_CLAIMED -> stringResource(R.string.reward_already_claimed, current.reward)
                        current.reward.isEmpty() -> stringResource(R.string.claimed_today)
                        else -> stringResource(R.string.reward_claimed, current.reward)
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
                val cheers = stringArrayResource(game.world.cheers)
                if (claimed) Text(cheers[(today().toEpochDay() % cheers.size).toInt()], color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (paused) {
                    Button({ actions.setPaused(false) }, Modifier.fillMaxWidth().sizeIn(minHeight = 56.dp)) { Text(stringResource(R.string.resume)) }
                } else if (!running && current?.needsYou == true) {
                    Button(if (current.status == Status.ERROR) actions.tryAgain else actions.logIn, Modifier.fillMaxWidth().sizeIn(minHeight = 56.dp)) {
                        Text(
                            stringResource(
                                when (current.status) {
                                    Status.LOGIN -> R.string.log_in_again
                                    Status.CAPTCHA -> R.string.check_in_by_hand
                                    else -> R.string.try_again
                                },
                            ),
                        )
                    }
                }
                extra()
            }
        }
    }
}

@Composable
private fun Sheet(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Surface(modifier, RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(24.dp),
            Arrangement.spacedBy(12.dp),
            content = content,
        )
    }

@Composable
private fun Scene(game: Game, active: Boolean) {
    val time = remember { mutableFloatStateOf(0f) }
    // Only the visible world moves, at 30 frames a second: plenty for a slow drift, and kind to batteries and modest phones.
    // Android's "remove animations" setting freezes it.
    if (active) LaunchedEffect(Unit) {
        while (coroutineContext[MotionDurationScale]?.scaleFactor != 0f) {
            withFrameMillis { time.floatValue = it % 60_000 / 60_000f }
            delay(25)
        }
    }
    Canvas(Modifier.fillMaxSize().clip(RectangleShape)) { game.world.scene(this, time.floatValue) }
}

/** Tapping today's stamp turns it over to show the month's stamp card. Turning back stamps it again. */
@Composable
private fun FlippingStamp(game: Game, stamp: Stamp) {
    val haptics = LocalHapticFeedback.current
    var showCard by rememberSaveable { mutableStateOf(false) }
    val turn by animateFloatAsState(if (showCard) 180f else 0f, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessLow))
    val label = stringResource(if (showCard) R.string.hide_card else R.string.show_card)
    Box(
        Modifier
            .graphicsLayer {
                rotationY = turn
                cameraDistance = 16f
            }
            .clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = label) {
                showCard = !showCard
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            },
        Alignment.Center,
    ) {
        if (turn < 90f) {
            StampMark(game, R.drawable.ic_check, stamp.days)
        } else {
            // Mirrored, because it is painted on the back.
            StampCard(game, stamp.date, stamp.days, Modifier.graphicsLayer { rotationY = 180f }.widthIn(max = 340.dp).aspectRatio(1.15f))
        }
    }
}

/** The stamp lands with a bounce when a claim arrives. Just for fun, its shape can be spun. */
@Composable
private fun StampMark(game: Game, @DrawableRes icon: Int, days: Int = 0) {
    val done = icon == R.drawable.ic_check
    val scale = remember { Animatable(1f) }
    LaunchedEffect(done) {
        if (done) {
            scale.snapTo(1.6f)
            scale.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow))
        }
    }
    val spin = remember { Animatable(0f) }
    val morph by animateFloatAsState(if (done) 1f else 0f, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessLow))
    val shape = remember(game) { Morph(MaterialShapes.Circle, game.world.shape) }.let { m -> remember(m, morph) { MorphShape(m, morph) } }
    val colors = MaterialTheme.colorScheme
    val description = stringResource(if (done) R.string.claimed_today else R.string.not_claimed)
    BoxWithConstraints(
        Modifier
            .sizeIn(maxWidth = 240.dp, maxHeight = 240.dp)
            .aspectRatio(1f)
            .spinnable(spin)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                rotationZ = if (done) -8f else 0f
            }
            .semantics(mergeDescendants = true) { contentDescription = description },
        Alignment.Center,
    ) {
        // Only the shape spins, so the print stays readable.
        Box(
            Modifier.matchParentSize().graphicsLayer { rotationZ = spin.value }
                .clip(shape).background(if (done) colors.primary else colors.surface).emptySlot(!done, colors.primary),
        )
        val size = maxWidth // the print grows and shrinks with the stamp, not with the text setting
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(painterResource(icon), null, Modifier.size(size * 0.35f), if (done) colors.onPrimary else colors.primary)
            if (days > 0) Row(horizontalArrangement = Arrangement.spacedBy(size * 0.03f), verticalAlignment = Alignment.CenterVertically) {
                val print = with(LocalDensity.current) { (size * 0.1f).toSp() }
                Text(stringResource(R.string.day, days), color = colors.onPrimary, fontSize = print, lineHeight = print, style = MaterialTheme.typography.titleLargeEmphasized)
                Icon(painterResource(R.drawable.ic_card), null, Modifier.size(size * 0.11f), colors.onPrimary) // hints at the card behind
            }
        }
    }
}

/** A dashed ring, like the open days on the stamp card. It also keeps dark stamps visible on dark scenes. */
private fun Modifier.emptySlot(show: Boolean, color: Color) = if (!show) this else drawWithContent {
    drawContent()
    val line = size.minDimension / 60 + 1.dp.toPx()
    val dash = size.minDimension * PI.toFloat() / 48 // 24 whole dashes around the ring
    drawCircle(color, size.minDimension / 2 - line * 1.5f, style = Stroke(line, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash))))
}

/**
 * Turns [spin] with the finger, ticking like a dial. A flick keeps it whirling until it settles upright.
 * Only an up or down stroke starts it, because a sideways one belongs to the pager.
 */
@Composable
private fun Modifier.spinnable(spin: Animatable<Float, AnimationVector1D>): Modifier {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    return pointerInput(spin) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val start = awaitVerticalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() } ?: return@awaitEachGesture
            val center = size.center.toOffset()
            val velocity = VelocityTracker1D(isDataDifferential = false)
            var angle = spin.value
            drag(start.id) { change ->
                val from = change.previousPosition - center
                val to = change.position - center
                change.consume()
                if (to.getDistance() < size.width / 10f) return@drag // too close to the middle to tell a direction
                val before = angle
                angle += atan2(from.x * to.y - from.y * to.x, from.x * to.x + from.y * to.y) * 180 / PI.toFloat()
                velocity.addDataPoint(change.uptimeMillis, angle)
                if (floor(before / 30) != floor(angle / 30)) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                scope.launch { spin.snapTo(angle) }
            }
            scope.launch {
                spin.animateDecay(velocity.calculateVelocity().coerceIn(-2500f, 2500f), exponentialDecay(frictionMultiplier = 0.5f))
                spin.animateTo((spin.value / 360).roundToInt() * 360f, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessVeryLow))
                spin.snapTo(0f)
            }
        }
    }
}

private class MorphShape(private val morph: Morph, private val progress: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = morph.toPath(progress.coerceAtLeast(0f)).asComposePath()
        path.transform(Matrix().apply { scale(size.width, size.height) })
        return Outline.Generic(path)
    }
}

/** The day at a glance, and a shortcut to each page. Dots share the width, so all six fit on narrow cover screens. */
@Composable
private fun Dot(game: Game, stamp: Stamp?, paused: Boolean, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val description = "${game.title}, ${stamp.summary()}"
    Box(
        modifier.height(48.dp).widthIn(max = 48.dp).fillMaxWidth().clip(CircleShape).selectable(selected, role = Role.Tab, onClick = onClick)
            .semantics { contentDescription = description },
        Alignment.Center,
    ) { Badge(game, stamp, paused, if (selected) 34 else 24) }
}

@Composable
private fun Badge(game: Game, stamp: Stamp?, paused: Boolean, size: Int) {
    val done = stamp?.claimedToday == true
    val colors = game.world.colors
    Box(Modifier.size(size.dp).clip(if (done) game.world.shape.toShape() else CircleShape).background(if (done) colors.primary else colors.surface).emptySlot(!done, colors.primary), Alignment.Center) {
        Icon(painterResource(stamp.icon(paused)), null, Modifier.size((size * 0.6f).dp), if (done) colors.onPrimary else colors.primary)
    }
}

@Composable
private fun Stamp?.summary() = when {
    this?.claimedToday == true -> reward.ifEmpty { stringResource(R.string.claimed_today) }
    this?.needsYou == true -> stringResource(R.string.needs_you)
    else -> stringResource(R.string.not_claimed)
}

/** The one place that decides what each state looks like: "!" only ever means that the user must act. */
@DrawableRes
fun Stamp?.icon(paused: Boolean) = when {
    this?.claimedToday == true -> R.drawable.ic_check
    paused -> R.drawable.ic_pause
    this?.needsYou == true || this?.status == Status.NOT_PLAYED -> R.drawable.ic_alert // shown only when no game has a character
    else -> R.drawable.ic_wait
}

@Composable
private fun GameList(
    modifier: Modifier, games: List<Game>, state: Snapshot, selected: Game, onSelect: (Game) -> Unit, keepAlive: KeepAlive, actions: Actions,
) {
    Column(modifier.fillMaxHeight().verticalScroll(rememberScrollState()).safeDrawingPadding().padding(12.dp), Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmallEmphasized, color = MaterialTheme.colorScheme.onSurface)
            Menu(state, actions)
        }
        games.forEach { game ->
            Surface(
                selected = game == selected,
                onClick = { onSelect(game) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(if (game == selected) 28.dp else 16.dp),
                color = if (game == selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
            ) {
                Row(Modifier.padding(12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Badge(game, state.stamps[game], state.paused, 36)
                    Column {
                        Text(game.title, style = MaterialTheme.typography.titleMedium)
                        Text(state.stamps[game].summary(), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        KeepRunning(keepAlive, actions)
    }
}

/** Shown only while Android could silently stop the daily check-in. */
@Composable
private fun KeepRunning(keepAlive: KeepAlive, actions: Actions) {
    if (keepAlive.notifications && keepAlive.unrestricted) return
    Surface(Modifier.fillMaxWidth().padding(top = 8.dp), RoundedCornerShape(24.dp), MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.keep_title), style = MaterialTheme.typography.titleMedium)
            if (!keepAlive.unrestricted) {
                Text(stringResource(R.string.keep_unused), style = MaterialTheme.typography.bodyMedium)
                FilledTonalButton(actions.stayAwake) { Text(stringResource(R.string.keep_unused_button)) }
            }
            if (!keepAlive.notifications) {
                Text(stringResource(R.string.keep_notifications), style = MaterialTheme.typography.bodyMedium)
                FilledTonalButton(actions.allowNotifications) { Text(stringResource(R.string.keep_notifications_button)) }
            }
        }
    }
}

@Composable
private fun Menu(state: Snapshot, actions: Actions) {
    var open by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    Box {
        IconButton({ open = true }) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface), Alignment.Center) {
                Icon(painterResource(R.drawable.ic_more), stringResource(R.string.menu), tint = MaterialTheme.colorScheme.onSurface)
            }
        }
        DropdownMenu(open, { open = false }, Modifier.widthIn(min = 180.dp)) {
            @Composable
            fun Item(@StringRes label: Int, checked: Boolean? = null, action: () -> Unit) = DropdownMenuItem(
                text = { Text(stringResource(label)) },
                onClick = {
                    open = false
                    action()
                },
                modifier = if (checked == null) Modifier else Modifier.semantics { toggleableState = ToggleableState(checked) },
                trailingIcon = if (checked != null) ({ Switch(checked, null) }) else null,
            )
            Item(R.string.open_hoyolab, action = actions.visitHoyolab)
            Item(R.string.menu_reward_news, state.rewardNews) { actions.setRewardNews(!state.rewardNews) }
            actions.addWidget?.let { Item(R.string.menu_widget, action = it) }
            if (!state.paused) Item(R.string.menu_pause) { actions.setPaused(true) } // resuming has its own big button
            Item(R.string.menu_log_out) { leaving = true }
        }
    }
    if (leaving) {
        AlertDialog(
            onDismissRequest = { leaving = false },
            title = { Text(stringResource(R.string.log_out_title)) },
            text = { Text(stringResource(R.string.log_out_text)) },
            confirmButton = { TextButton(actions.logOut) { Text(stringResource(R.string.menu_log_out)) } },
            dismissButton = { TextButton({ leaving = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun StatusBarIcons(game: Game) {
    val window = (LocalActivity.current as? ComponentActivity)?.window ?: return
    SideEffect { WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = game.world.light }
}
