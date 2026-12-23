package com.imkks.menshealth.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.imkks.menshealth.MainActivity

/**
 * Home-screen widget (Stitch batch 4 #12): week ring + next session + Start.
 * Two variants — standard and discreet (ring + minutes + Start only, no
 * health words, neutral label).
 *
 * Data contract: the widget does NOT read the repository/DataStore (the
 * profile store is private to AppRepository). The coordinator writes a
 * SharedPreferences snapshot and refreshes the widget whenever progress,
 * plan or discreet settings change:
 *
 *   WidgetSnapshot.write(context, weekDone, weekTotal, nextLabel, discreet)
 *   WidgetSnapshot.refresh(context)   // suspend; call after write
 *
 * Snapshot file "widget_snapshot", keys:
 *   weekDone  Int     trained days this week
 *   weekTotal Int     planned days this week (default 7)
 *   nextLabel String  e.g. "Foundation · about 1½ min"
 *                     (discreet variant shows only its first "·" segment
 *                     if it contains no health words — safer: coordinator
 *                     should pass a neutral label when discreet is on;
 *                     the widget falls back to "Short session" if unsure, below)
 *   discreet  Boolean when true, even the standard widget renders discreet
 *
 * Start deep-links to MainActivity with extra action="start"
 * (MainActivity already forwards it as AppNav initialAction).
 */
object WidgetSnapshot {
    const val PREFS_NAME = "widget_snapshot"
    const val KEY_WEEK_DONE = "weekDone"
    const val KEY_WEEK_TOTAL = "weekTotal"
    const val KEY_NEXT_LABEL = "nextLabel"
    const val KEY_DISCREET = "discreet"

    fun write(
        context: Context,
        weekDone: Int,
        weekTotal: Int,
        nextLabel: String,
        discreet: Boolean,
    ) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_WEEK_DONE, weekDone)
            .putInt(KEY_WEEK_TOTAL, weekTotal)
            .putString(KEY_NEXT_LABEL, nextLabel)
            .putBoolean(KEY_DISCREET, discreet)
            .apply()
    }

    suspend fun refresh(context: Context) {
        MensHealthWidget(discreetVariant = false).updateAll(context)
        MensHealthWidget(discreetVariant = true).updateAll(context)
    }
}

class MensHealthWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MensHealthWidget(discreetVariant = false)
}

class MensHealthWidgetDiscreetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MensHealthWidget(discreetVariant = true)
}

class MensHealthWidget(private val discreetVariant: Boolean) : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefs = context.getSharedPreferences(
            WidgetSnapshot.PREFS_NAME, Context.MODE_PRIVATE,
        )
        val weekDone = prefs.getInt(WidgetSnapshot.KEY_WEEK_DONE, 0).coerceAtLeast(0)
        val weekTotal = prefs.getInt(WidgetSnapshot.KEY_WEEK_TOTAL, 7).coerceAtLeast(1)
        val nextLabel = prefs.getString(WidgetSnapshot.KEY_NEXT_LABEL, null)
            ?.takeIf { it.isNotBlank() } ?: "Short session"
        val discreet = discreetVariant ||
            prefs.getBoolean(WidgetSnapshot.KEY_DISCREET, false)
        provideContent {
            WidgetContent(
                weekDone = weekDone.coerceAtMost(weekTotal),
                weekTotal = weekTotal,
                nextLabel = nextLabel,
                discreet = discreet,
            )
        }
    }
}

// Aurora palette as plain colors (Glance has no Compose theme here by design:
// glance-material3 theming is avoided to keep the widget surface predictable).
private val WidgetInk = Color(0xFF0A1B2E)
private val WidgetTeal = Color(0xFF14B8A6)
private val WidgetMint = Color(0xFF6EE7C8)
private val WidgetText = Color(0xFFF2F7F5)
private val WidgetMuted = Color(0xFF9FB4B5)
private val WidgetTrack = Color(0x33FFFFFF)

@Composable
private fun WidgetContent(
    weekDone: Int,
    weekTotal: Int,
    nextLabel: String,
    discreet: Boolean,
) {
    val size = LocalSize.current
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(WidgetInk))
            .cornerRadius(24.dp)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = "$weekDone/$weekTotal",
                    style = TextStyle(
                        color = ColorProvider(WidgetText),
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Text(
                    text = if (discreet) "this week" else "days this week",
                    style = TextStyle(
                        color = ColorProvider(WidgetMuted),
                        fontSize = 13.sp,
                    ),
                )
            }
            // Start button: whole pill is the deep link.
            Box(
                modifier = GlanceModifier
                    .background(ColorProvider(WidgetTeal))
                    .cornerRadius(50.dp)
                    .clickable(actionRunCallback<StartSessionAction>())
                    .padding(horizontal = 22.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Start",
                    style = TextStyle(
                        color = ColorProvider(WidgetInk),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
            }
        }
        Spacer(modifier = GlanceModifier.height(12.dp))
        // Week progress bar sized from the real widget width.
        val trackWidth = (size.width - 32.dp).coerceAtLeast(40.dp)
        val fillWidth = trackWidth * (weekDone.toFloat() / weekTotal.toFloat())
        Box(
            modifier = GlanceModifier
                .width(trackWidth)
                .height(8.dp)
                .background(ColorProvider(WidgetTrack))
                .cornerRadius(50.dp),
        ) {
            if (weekDone > 0) {
                Box(
                    modifier = GlanceModifier
                        .width(fillWidth.coerceAtLeast(8.dp))
                        .height(8.dp)
                        .background(ColorProvider(WidgetMint))
                        .cornerRadius(50.dp),
                ) {}
            }
        }
        Spacer(modifier = GlanceModifier.height(10.dp))
        Text(
            text = if (discreet) discreetLabel(nextLabel) else nextLabel,
            style = TextStyle(
                color = ColorProvider(WidgetMuted),
                fontSize = 13.sp,
            ),
            maxLines = 1,
        )
    }
}

/**
 * Discreet label: keep only a neutral duration-like label. If the snapshot
 * label names the anchor/level/session, fall back to "Short session" —
 * the home screen must not reveal what this is.
 */
private fun discreetLabel(nextLabel: String): String {
    val lower = nextLabel.lowercase()
    val revealing = listOf(
        "kegel", "pelvic", "level", "coffee", "teeth", "wake", "lunch",
        "workout", "sleep", "session", "men",
    )
    return if (revealing.any { it in lower }) "Short session" else nextLabel
}

/** Start pill: deep-link into the player via MainActivity extra action=start. */
class StartSessionAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val intent = Intent(context, MainActivity::class.java).apply {
            putExtra("action", "start")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        context.startActivity(intent)
    }
}
