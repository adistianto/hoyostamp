package io.github.adistianto.hoyostamp

import android.content.Context
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.components.Scaffold
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle

class StampWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) = provideContent {
        val state = Store(context).snapshot()
        val games = state.stamps.filterValues { it.status != Status.NOT_PLAYED }.toList()
        val claimed = games.count { (_, s) -> s.done && s.date == today() }
        val open = GlanceModifier.clickable(actionStartActivity<MainActivity>())
        GlanceTheme {
            Scaffold(modifier = open, horizontalPadding = 16.dp) {
                LazyColumn {
                    item {
                        Text(
                            when {
                                !state.loggedIn -> context.getString(R.string.widget_log_in)
                                state.paused -> context.getString(R.string.widget_paused)
                                games.isEmpty() -> context.getString(R.string.widget_waiting)
                                claimed == games.size -> context.getString(R.string.widget_all_done)
                                else -> context.getString(R.string.widget_progress, claimed, games.size)
                            },
                            open.padding(top = 14.dp, bottom = 6.dp).fillMaxWidth(),
                            TextStyle(GlanceTheme.colors.primary, 18.sp, FontWeight.Bold),
                        )
                    }
                    items(games) { (game, stamp) ->
                        val done = stamp.done && stamp.date == today()
                        Row(open.padding(vertical = 4.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                ImageProvider(if (done) R.drawable.ic_check else R.drawable.ic_alert),
                                context.getString(if (done) R.string.claimed_today else R.string.not_stamped),
                                GlanceModifier.size(18.dp),
                                colorFilter = ColorFilter.tint(if (done) GlanceTheme.colors.primary else GlanceTheme.colors.error),
                            )
                            Spacer(GlanceModifier.width(8.dp))
                            Text(
                                if (done && stamp.reward.isNotEmpty()) stamp.reward else game.title,
                                style = TextStyle(GlanceTheme.colors.onSurface, 14.sp),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

class StampWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = StampWidget()
}
