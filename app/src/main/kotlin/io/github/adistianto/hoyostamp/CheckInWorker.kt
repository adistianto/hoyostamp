package io.github.adistianto.hoyostamp

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.glance.appwidget.updateAll
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit.HOURS
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class CheckInWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    private val store = Store(context)

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val session = store.session() ?: return@withContext Result.success()
        val claimed = mutableMapOf<Game, Stamp>()
        val complete = checkInAll(session, store.snapshot().stamps, realHttp) { game, stamp ->
            if (isStopped) return@checkInAll // the user logged out
            store.save(game, stamp)
            if (stamp.status == Status.CLAIMED) claimed[game] = stamp
        }
        StampWidget().updateAll(applicationContext)
        notifyProblems()
        if (claimed.isNotEmpty() && store.snapshot().rewardNews) notifyRewards(claimed)
        if (complete) Result.success() else Result.retry()
    }

    private fun notifyProblems() {
        val problems = store.snapshot().stamps.filterValues { it.date == today() && !it.done }
        if (problems.isEmpty()) return NotificationManagerCompat.from(applicationContext).cancel(PROBLEMS)
        val text = if (problems.values.any { it.status == Status.LOGIN }) {
            applicationContext.getString(R.string.problem_login)
        } else {
            problems.entries.joinToString("\n") { (game, stamp) -> "${game.title}: ${stamp.problem(applicationContext.resources)}" }
        }
        if (canNotify() && store.shouldNotify("${today()} $text")) {
            notify(PROBLEMS, R.string.channel_problems, NotificationManager.IMPORTANCE_DEFAULT, R.drawable.ic_alert, applicationContext.getString(R.string.problem_title), text)
        }
    }

    private fun notifyRewards(claimed: Map<Game, Stamp>) {
        if (!canNotify()) return
        val title = applicationContext.resources.getQuantityString(R.plurals.rewards_title, claimed.size, claimed.size)
        val text = claimed.entries.joinToString("\n") { (game, stamp) -> "${game.title}: ${stamp.reward.ifEmpty { applicationContext.getString(R.string.claimed_today) }}" }
        notify(REWARDS, R.string.channel_rewards, NotificationManager.IMPORTANCE_LOW, R.drawable.ic_check, title, text)
    }

    private fun canNotify() = Build.VERSION.SDK_INT < 33 ||
        applicationContext.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission") // callers ask canNotify() first
    private fun notify(id: Int, @StringRes channel: Int, importance: Int, @DrawableRes icon: Int, title: String, text: String) {
        val manager = NotificationManagerCompat.from(applicationContext)
        manager.createNotificationChannel(NotificationChannel("$id", applicationContext.getString(channel), importance))
        val open = Intent(applicationContext, MainActivity::class.java)
        manager.notify(
            id,
            NotificationCompat.Builder(applicationContext, "$id")
                .setSmallIcon(icon)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .setContentIntent(PendingIntent.getActivity(applicationContext, 0, open, PendingIntent.FLAG_IMMUTABLE))
                .build(),
        )
    }

    companion object {
        const val NOW = "check-in-now"
        private const val PROBLEMS = 1
        private const val REWARDS = 2
        private const val DAILY = "check-in-daily"
        private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        /** Runs now, and keeps the background schedule alive. A run with nothing left to claim makes no request. */
        fun start(context: Context) {
            val work = WorkManager.getInstance(context)
            work.enqueueUniqueWork(
                NOW, ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<CheckInWorker>().setConstraints(online).build(),
            )
            work.enqueueUniquePeriodicWork(
                DAILY, ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<CheckInWorker>(4, HOURS).setConstraints(online).setInitialDelay(4, HOURS).build(),
            )
        }

        fun stop(context: Context) {
            val work = WorkManager.getInstance(context)
            work.cancelUniqueWork(NOW)
            work.cancelUniqueWork(DAILY)
            NotificationManagerCompat.from(context).cancelAll()
        }
    }
}

fun Stamp.problem(resources: Resources): String = when (status) {
    Status.CLAIMED, Status.ALREADY_CLAIMED, Status.NOT_PLAYED -> ""
    Status.LOGIN -> resources.getString(R.string.problem_login)
    Status.CAPTCHA -> resources.getString(R.string.problem_captcha)
    Status.ERROR -> resources.getString(R.string.problem_error, error)
}
