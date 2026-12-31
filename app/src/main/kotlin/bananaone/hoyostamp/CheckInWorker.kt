package bananaone.hoyostamp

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
import androidx.core.net.toUri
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
        if (store.snapshot().paused) return@withContext Result.success()
        val session = store.session() ?: return@withContext Result.success()
        val claimed = mutableMapOf<Game, Stamp>()
        var changed = false
        val lastTry = runAttemptCount >= 2 // about two minutes after the first
        val complete = checkInAll(session, store.snapshot().games, store.snapshot().stamps, lastTry, realHttp) { game, stamp ->
            if (isStopped) return@checkInAll // paused or logged out
            store.save(game, stamp)
            changed = true
            if (stamp.status == Status.CLAIMED) claimed[game] = stamp
        }
        if (changed) StampWidget().updateAll(applicationContext)
        notifyProblems()
        if (claimed.isNotEmpty() && store.snapshot().rewardNews) notifyRewards(claimed)
        if (!isStopped && store.startDailyQuestions()) askDailyQuestions(session)
        if (complete) Result.success() else Result.retry()
    }

    /** Nice to know, so nothing is retried before tomorrow. */
    private fun askDailyQuestions(session: Session) {
        val account = nickname(session, realHttp) ?: store.snapshot().account ?: session.accountId
        if (isStopped) return // logged out meanwhile
        account?.let(store::setAccount)
        val version = latestVersion(realHttp) ?: return
        if (store.setLatest(version) && canNotify()) {
            val text = applicationContext.getString(R.string.update_text)
            notify(
                UPDATE, R.string.channel_update, NotificationManager.IMPORTANCE_LOW, R.drawable.ic_update, applicationContext.getString(R.string.update_title, version), text,
                Intent(Intent.ACTION_VIEW, LATEST_RELEASE.toUri()),
            )
        }
    }

    private fun notifyProblems() {
        val text = store.snapshot().stamps.problems(applicationContext.resources)
            ?: return NotificationManagerCompat.from(applicationContext).cancel(PROBLEMS)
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
    private fun notify(id: Int, @StringRes channel: Int, importance: Int, @DrawableRes icon: Int, title: String, text: String, open: Intent = Intent(applicationContext, MainActivity::class.java)) {
        val manager = NotificationManagerCompat.from(applicationContext)
        manager.createNotificationChannel(NotificationChannel("$id", applicationContext.getString(channel), importance))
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
        private const val UPDATE = 3
        private const val DAILY = "check-in-daily"
        private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        /**
         * Runs now, and keeps the background schedule alive. A run with nothing left to claim makes no request.
         * [again] skips the wait after a failed run.
         */
        fun start(context: Context, again: Boolean = false) {
            val work = WorkManager.getInstance(context)
            work.enqueueUniqueWork(
                NOW, if (again) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<CheckInWorker>().setConstraints(online).build(),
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

/** One message for everything that needs the user today, or null when nothing does. */
fun Map<Game, Stamp>.problems(resources: Resources): String? {
    val problems = filterValues { it.needsYou }
    if (problems.values.any { it.status == Status.LOGIN }) return resources.getString(R.string.problem_login)
    return problems.entries.joinToString("\n") { (game, stamp) -> "${game.title}: ${stamp.problem(resources)}" }.ifEmpty { null }
}

fun Stamp.problem(resources: Resources): String = when (status) {
    Status.CLAIMED, Status.ALREADY_CLAIMED -> ""
    Status.NOT_PLAYED -> resources.getString(R.string.no_characters)
    Status.LOGIN -> resources.getString(R.string.problem_login)
    Status.CAPTCHA -> resources.getString(R.string.problem_captcha)
    Status.ERROR -> if (error.isEmpty()) resources.getString(R.string.problem_no_answer) else resources.getString(R.string.problem_error, error)
}
