package mv.mns.ngo

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.NotifyRules
import mv.mns.ngo.data.ReminderPlan

/**
 * Reminders of one's classes, set on the phone with Android's alarms (owner, 2026-12-03: "like the prayer time
 * notifications ... even offline"): the phone keeps the coming two weeks of its classes (written whenever Home has
 * them), and one alarm waits for the next reminder; when it rings, that reminder is shown and the next one set. Set
 * again after the phone restarts. On the minute where "Alarms and reminders" is allowed (Android 12 and newer ask the
 * person), otherwise within a few minutes.
 */
object ClassReminders {
    private const val PREFS = "classReminders"
    private const val EXTRA_AT = "at"

    /** The days of classes kept ahead. */
    const val DAYS = 14

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun choices(context: Context): ReminderPlan.Choices = prefs(context).let { p ->
        ReminderPlan.Choices(p.getBoolean("on", true), p.getBoolean("atStart", true), p.getInt("before", 10))
    }

    fun saveChoices(context: Context, c: ReminderPlan.Choices) {
        prefs(context).edit().putBoolean("on", c.on).putBoolean("atStart", c.atStart).putInt("before", c.before).apply()
        scheduleNext(context)
    }

    /** This organisation's coming classes, as Home has them now; the other organisations' are kept. */
    fun update(context: Context, org: String, meets: List<ReminderPlan.Meet>) {
        val p = prefs(context)
        val kept = ReminderPlan.read(p.getString("meets", null)).filter { it.org != org }
        val all = kept + meets
        val json = ReminderPlan.write(all)
        if (json == p.getString("meets", null)) return
        p.edit().putString("meets", json).apply()
        scheduleNext(context)
    }

    /** Whether reminders can come on the minute (Android 12 and newer ask the person once, in the phone's settings). */
    fun exact(context: Context): Boolean = Build.VERSION.SDK_INT < 31 ||
        context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true

    /** Opens the phone's "Alarms and reminders" setting for this app. */
    fun openExactSetting(context: Context) {
        if (Build.VERSION.SDK_INT < 31) return
        runCatching {
            context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, android.net.Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private fun intent(context: Context, at: Long) = PendingIntent.getBroadcast(context, 7301,
        Intent(context, Receiver::class.java).putExtra(EXTRA_AT, at), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** Sets the one alarm for the next reminder (or none). */
    fun scheduleNext(context: Context, after: Long = System.currentTimeMillis()) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val next = ReminderPlan.dues(ReminderPlan.read(prefs(context).getString("meets", null)), choices(context), after).firstOrNull()
        if (next == null) { alarms.cancel(intent(context, 0)); return }
        val pending = intent(context, next.at)
        runCatching {
            if (exact(context)) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.at, pending)
            // Without the permission Android may hold it a little; asked to ring within five minutes of the time.
            else alarms.setWindow(AlarmManager.RTC_WAKEUP, next.at, 5 * 60_000L, pending)
        }
    }

    /** Shows every reminder due at [at] (several classes may begin together). */
    private fun ring(context: Context, at: Long) {
        val due = ReminderPlan.dues(ReminderPlan.read(prefs(context).getString("meets", null)), choices(context), at - 1).filter { it.at == at }
        val now = java.text.SimpleDateFormat("HH:mm", java.util.Locale.ROOT).format(java.util.Date())
        due.forEach { d ->
            val shown = Notifications.reminder(context, d)
            when (NotifyRules.how(NotifyRules.CLASS_REMINDER, d.meet.date, true, NotifyChoices.load(context), now, Conditions.today())) {
                NotifyRules.How.NOT_SHOWN -> Unit
                NotifyRules.How.QUIET -> Notifications.show(context, shown.copy(channel = Notifications.QUIET))
                NotifyRules.How.LOUD -> Notifications.show(context, shown)
            }
        }
    }

    /** The alarm ringing, or the phone restarted (alarms are forgotten then): shows what is due, sets the next. */
    class Receiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val at = intent.getLongExtra(EXTRA_AT, 0L)
            if (at > 0) ring(context, at)
            scheduleNext(context, maxOf(at, System.currentTimeMillis()))
        }
    }
}
