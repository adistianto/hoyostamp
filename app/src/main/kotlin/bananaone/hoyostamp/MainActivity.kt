package bananaone.hoyostamp

import android.Manifest
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.IntentCompat
import androidx.core.content.PackageManagerCompat
import androidx.core.content.UnusedAppRestrictionsConstants.API_30
import androidx.core.content.UnusedAppRestrictionsConstants.API_30_BACKPORT
import androidx.core.content.UnusedAppRestrictionsConstants.API_31
import androidx.core.net.toUri
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.work.WorkInfo
import androidx.work.WorkManager
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = Store(this)
        setContent {
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            val state by store.snapshots.collectAsStateWithLifecycle(remember { store.snapshot() })
            val work by remember { WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(CheckInWorker.NOW) }
                .collectAsStateWithLifecycle(emptyList())
            var browsing by remember { mutableStateOf(false) }
            var keepAlive by remember { mutableStateOf<KeepAlive?>(null) }

            LifecycleResumeEffect(state.loggedIn, state.paused) {
                if (state.loggedIn && !state.paused) CheckInWorker.start(context)
                keepAlive(context) { keepAlive = it }
                onPauseOrDispose { }
            }
            LaunchedEffect(state.loggedIn, keepAlive) {
                // Nothing to set up. If Android takes a setting back later, the menu says so instead.
                if (state.loggedIn && keepAlive?.complete == true) store.setSetupSeen()
            }
            val askNotifications = rememberLauncherForActivityResult(RequestPermission()) { granted ->
                // Android stops showing the dialog after two refusals, so fall back to settings.
                if (granted) keepAlive = keepAlive?.copy(notifications = true)
                else openNotificationSettings()
            }
            fun allowNotifications() {
                if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) else openNotificationSettings()
            }
            val openSettings = rememberLauncherForActivityResult(StartActivityForResult()) { }

            Crossfade(browsing, animationSpec = tween(500)) { onWebsite -> if (onWebsite) {
                // A session is passed only for a CAPTCHA: an expired one must not count as a fresh login.
                val current = remember { store.session().takeIf { state.stamps.values.none { it.status == Status.LOGIN } } }
                HoyoStampTheme(Game.STAR_RAIL) {
                    HoyolabPage(current) { session ->
                        browsing = false
                        // Unchanged after a CAPTCHA, so today's stamps stay.
                        if (session != null && session.cookie != current?.cookie) store.logIn(session)
                        if (store.snapshot().loggedIn) CheckInWorker.start(context, again = true)
                    }
                }
            } else {
                HoyoStamp(
                    state = state,
                    running = work.any { it.state == WorkInfo.State.RUNNING },
                    keepAlive = keepAlive ?: KeepAlive(),
                    actions = Actions(
                        logIn = { browsing = true },
                        tryAgain = { CheckInWorker.start(context, again = true) },
                        allowNotifications = ::allowNotifications,
                        setRewardNews = { on ->
                            store.setRewardNews(on)
                            if (on && keepAlive?.notifications == false) allowNotifications()
                        },
                        setPaused = { on ->
                            store.setPaused(on) // resuming starts a check-in through the effect above
                            if (on) CheckInWorker.stop(context)
                            scope.launch { StampWidget().updateAll(context) }
                        },
                        arrange = { order, off ->
                            val before = store.snapshot()
                            store.arrange(order, off)
                            // A game switched on is claimed now. One switched off takes its problem message along.
                            if (off != before.off && !before.paused) CheckInWorker.start(context, again = !off.containsAll(before.off))
                            scope.launch { StampWidget().updateAll(context) }
                        },
                        visitHoyolab = { open(packageManager.getLaunchIntentForPackage("com.mihoyo.hoyolab") ?: Intent(Intent.ACTION_VIEW, HOYOLAB.toUri())) },
                        openLink = { open(Intent(Intent.ACTION_VIEW, it.toUri())) },
                        leaveSetup = store::setSetupSeen,
                        stayAwake = { openSettings.launch(IntentCompat.createManageUnusedAppRestrictionsIntent(context, packageName)) },
                        addWidget = {
                            scope.launch { GlanceAppWidgetManager(context).requestPinGlanceAppWidget(StampWidgetReceiver::class.java) }
                            Unit
                        }.takeIf { AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported },
                        logOut = {
                            CheckInWorker.stop(context)
                            store.logOut()
                            clearBrowser()
                            scope.launch { StampWidget().updateAll(context) }
                        },
                    ),
                )
            } }
        }
    }
}

private fun Activity.open(page: Intent) {
    try {
        startActivity(page)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, R.string.no_browser, Toast.LENGTH_LONG).show()
    }
}

private fun Activity.openNotificationSettings() =
    startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))

/** Reports whether Android will let the app keep working while it is never opened. */
private fun keepAlive(context: Context, report: (KeepAlive) -> Unit) {
    val notifications = NotificationManagerCompat.from(context).areNotificationsEnabled()
    val status = PackageManagerCompat.getUnusedAppRestrictionsStatus(context)
    status.addListener({
        val restricted = runCatching { status.get() }.getOrNull() in setOf(API_30_BACKPORT, API_30, API_31)
        report(KeepAlive(notifications, !restricted))
    }, context.mainExecutor)
}
