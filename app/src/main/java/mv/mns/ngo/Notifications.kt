package mv.mns.ngo

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import android.provider.Settings
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.app.NotificationCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.FinanceEntry
import mv.mns.ngo.data.Money
import mv.mns.ngo.data.NotifyRules
import mv.mns.ngo.data.Push
import mv.mns.ngo.data.WorkTask
import mv.mns.ngo.ui.Dates

/**
 * Notifications on this phone. The bot sends only what happened (the kind, the organisation, a
 * name or an amount); the words are written here, in the language chosen in the app.
 *
 * Two kinds, as the owner asked (2026-11-01): Important (sound and vibration: approvals waiting,
 * answers to one's own entries and requests, meetings planned or started, features asked) and
 * Updates (quiet: member details to check, answers to suggested changes, meetings to record). Both are Android's own
 * notification categories, so each person can change or turn off each one in the phone's settings. On top of that,
 * each person chooses in the app which parts they hear about, and quiet hours ([NotifyRules], owner, 2026-11-11).
 */
object Notifications {
    const val IMPORTANT = "important"
    const val QUIET = "updates"

    /** The organisation a tapped notification is about; Home opens it. */
    const val EXTRA_ORG = "org"
    /** The class a tapped notification is about (a reminder, work given, marks): the class opens, not only Home. */
    const val EXTRA_CLASS = "class"
    /** The notice a tapped notification is about: it opens, not only Home. */
    const val EXTRA_NOTICE = "notice"
    /** The task a tapped notification is about: it opens in Tasks. */
    const val EXTRA_TASK = "task"

    /** A class to open, from a tapped notification: its organisation and the class; taken once it is opened. */
    val openClass = kotlinx.coroutines.flow.MutableStateFlow<Pair<String, String>?>(null)
    /** A notice to open, from a tapped notification: its organisation and the notice. */
    val openNotice = kotlinx.coroutines.flow.MutableStateFlow<Pair<String, String>?>(null)
    /** A task to open, from a tapped notification: its organisation and the task. */
    val openTask = kotlinx.coroutines.flow.MutableStateFlow<Pair<String, String>?>(null)

    data class Shown(val channel: String, val title: String, val text: String, val org: String, val orgName: String, val key: String,
                     /** A link to open from the notification itself ("Join on Zoom"), with its words. */
                     val link: String = "", val linkLabel: String = "",
                     /** What it is about ([classTopic] and the others); cleared from the phone once seen in the app. "": none. */
                     val topic: String = "")

    // What a notification is about (owner, 2026-12-12: as in Telegram or WhatsApp, a notification goes from the phone
    // once what it is about is seen in the app, so none stays behind and the app's badge counts only what is new).
    fun classTopic(org: String, classId: String) = "class|$org|$classId"
    fun groupTopic(org: String, groupId: String) = "group|$org|$groupId"
    fun entryTopic(org: String, id: String) = "entry|$org|$id"
    fun requestTopic(org: String, id: String) = "request|$org|$id"
    fun applicationsTopic(org: String) = "applications|$org"
    fun noticeTopic(org: String, id: String) = "notice|$org|$id"
    fun taskTopic(org: String, id: String) = "task|$org|$id"
    fun chatTopic(org: String, id: String) = "chat|$org|$id"

    /** The topic of a message from the bot, by its kind; "" for one cleared only when tapped. */
    fun topicOf(data: Map<String, String>): String {
        val org = data["org"].orEmpty()
        val kind = data["kind"].orEmpty()
        return when {
            kind.startsWith("class_") -> data["classId"]?.let { classTopic(org, it) }
            kind.startsWith("meeting_") -> data["groupId"]?.let { groupTopic(org, it) }
            kind.startsWith("entry_") -> data["id"]?.let { entryTopic(org, it) }
            kind.startsWith("request_") -> data["id"]?.let { requestTopic(org, it) }
            kind == "application_waiting" -> applicationsTopic(org)
            kind == "notice_posted" -> data["id"]?.let { noticeTopic(org, it) }
            kind.startsWith("task_") -> data["id"]?.let { taskTopic(org, it) }
            kind.startsWith("message_") -> data["id"]?.let { chatTopic(org, it) }
            else -> null
        }?.takeIf { org.isNotEmpty() }.orEmpty()
    }

    /** Takes the notifications about [topic] off the phone: what they are about has been seen in the app. */
    fun seen(context: Context, topic: String) {
        if (topic.isEmpty()) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        runCatching { manager.activeNotifications.filter { it.tag == topic }.forEach { manager.cancel(it.tag, it.id) } }
    }

    /** A reminder of a class (set on the phone, [ClassReminders]): it begins now or in some minutes; where; Join when online. */
    fun reminder(context: Context, d: mv.mns.ngo.data.ReminderPlan.Due): Shown {
        val c = inAppLanguage(context)
        val m = d.meet
        val title = if (d.before == 0) c.getString(R.string.notify_class_now, m.name)
            else c.resources.getQuantityString(R.plurals.notify_class_soon, d.before, m.name, d.before)
        val text = listOfNotNull(if (m.to.isNotEmpty()) c.getString(R.string.class_time_span, m.from, m.to) else m.from,
            if (m.online) c.getString(R.string.class_slot_online) else m.place.ifBlank { null }).joinToString(", ")
        return Shown(IMPORTANT, title, text, m.org, m.orgName, "${NotifyRules.CLASS_REMINDER}:${m.classId}:${m.date}:${d.before}", m.link,
            if (m.link.isNotEmpty()) c.getString(R.string.class_join, mv.mns.ngo.data.Minutes.serviceOf(m.link)) else "", classTopic(m.org, m.classId))
    }

    /** The words for a message from the bot, or null for a kind this version does not know. */
    fun words(context: Context, data: Map<String, String>): Shown? {
        val c = inAppLanguage(context)
        val org = data["org"].orEmpty()
        val orgName = data["orgName"].orEmpty()
        val amount = data["amount"]?.toLongOrNull()?.let { Money.shown(it) }.orEmpty()
        val who = data["who"].orEmpty()
        val approved = data["approved"] == "yes"
        fun shown(channel: String, title: Int, text: String, vararg titleArgs: String) =
            Shown(channel, c.getString(title, *titleArgs), text, org, orgName, "${data["kind"]}:${data["id"].orEmpty()}", topic = topicOf(data))
        val typeName = when (data["type"]) {
            FinanceEntry.IN -> c.getString(R.string.finance_money_in)
            FinanceEntry.TRANSFER -> c.getString(R.string.notify_type_transfer)
            else -> c.getString(R.string.finance_money_out)
        }
        return when (data["kind"]) {
            "entry_waiting" -> shown(IMPORTANT, R.string.notify_entry_waiting, c.getString(R.string.notify_entry_waiting_text, typeName, amount, who))
            "entry_decided" -> shown(IMPORTANT, when (data["decision"]) {
                FinanceEntry.REJECTED -> R.string.notify_entry_rejected
                FinanceEntry.NOT_APPROVED -> R.string.notify_entry_sent_back
                else -> if (approved) R.string.notify_entry_approved else R.string.notify_entry_not_approved
            }, listOf(c.getString(R.string.notify_entry_decided_text, typeName, amount), data["reason"].orEmpty())
                .filter { it.isNotBlank() }.joinToString(" "))
            "request_waiting" -> shown(IMPORTANT, R.string.notify_request_waiting,
                c.getString(R.string.notify_request_waiting_text, who, amount, data["about"].orEmpty()).trimEnd(' ', ':', '.') + ".")
            "request_decided" -> shown(IMPORTANT, if (approved) R.string.notify_request_approved else R.string.notify_request_not_approved,
                listOf(amount, data["about"].orEmpty()).filter { it.isNotBlank() }.joinToString(", "))
            "meeting_announced" -> shown(IMPORTANT, R.string.notify_meeting_announced,
                listOf(data["title"].orEmpty(), data["date"]?.let { Dates.shown(it) }.orEmpty(), data["time"].orEmpty())
                    .filter { it.isNotBlank() }.joinToString(", "), data["group"].orEmpty())
            "meeting_live" -> shown(IMPORTANT, R.string.notify_meeting_live, c.getString(R.string.notify_meeting_live_text), data["group"].orEmpty())
            "meeting_notice_waiting", "meeting_asked" -> shown(IMPORTANT,
                if (data["kind"] == "meeting_asked") R.string.notify_meeting_asked else R.string.notify_meeting_notice_waiting,
                listOf(data["title"].orEmpty(), data["date"]?.let { Dates.shown(it) }.orEmpty(), data["time"].orEmpty())
                    .filter { it.isNotBlank() }.joinToString(", "), data["group"].orEmpty())
            "feature_asked" -> shown(IMPORTANT, R.string.notify_feature_asked, c.getString(R.string.notify_feature_asked_text, orgName))
            "meeting_unrecorded" -> shown(QUIET, R.string.notify_meeting_unrecorded,
                c.getString(R.string.notify_meeting_unrecorded_text, listOf(data["title"].orEmpty(), data["date"]?.let { Dates.shown(it) }.orEmpty())
                    .filter { it.isNotBlank() }.joinToString(", ")), data["group"].orEmpty())
            "change_waiting" -> shown(QUIET, R.string.notify_change_waiting, c.getString(R.string.notify_change_waiting_text, who))
            // Messages (owner, 2026-12-28): who wrote, and what, as in any messaging app.
            "message_private" -> shown(IMPORTANT, R.string.notify_message_from, data["text"].orEmpty(), who)
            "message_chat" -> shown(IMPORTANT, R.string.notify_chat_in, c.getString(R.string.notify_chat_text, who, data["text"].orEmpty()), data["group"].orEmpty())
            "signature_waiting" -> shown(IMPORTANT, R.string.notify_signature_waiting, c.getString(R.string.notify_signature_waiting_text, who))
            "signature_approved" -> shown(IMPORTANT, R.string.notify_signature_approved, c.getString(R.string.notify_signature_approved_text))
            "application_waiting" -> shown(IMPORTANT, R.string.notify_application_waiting,
                c.resources.getQuantityString(R.plurals.notify_application_waiting_text, data["count"]?.toIntOrNull() ?: 1,
                    data["count"]?.toIntOrNull() ?: 1, data["source"].orEmpty()))
            // Classes (owner, 2026-12-02): work given, marks reaching the student, work due tomorrow, marks to approve.
            "class_work" -> shown(IMPORTANT, R.string.notify_class_work, listOf(data["title"].orEmpty(),
                data["due"]?.let { c.getString(R.string.class_work_due, Dates.shown(it)) }.orEmpty()).filter { it.isNotBlank() }.joinToString(". "),
                data["class"].orEmpty())
            "class_marks" -> shown(IMPORTANT, R.string.notify_class_marks, data["title"].orEmpty(), data["class"].orEmpty())
            // Attendance not marked (owner, 2026-12-07: classes accountable): 30 minutes after a class ended, its teachers
            // or who marks the teachers; once a day, who looks after a class with days 2 or more days old not marked.
            "class_unmarked" -> shown(IMPORTANT, R.string.notify_class_unmarked, c.getString(R.string.notify_class_unmarked_text,
                data["date"]?.let { Dates.shown(it) }.orEmpty()), data["class"].orEmpty())
            "teachers_unmarked" -> shown(IMPORTANT, R.string.notify_teachers_unmarked, c.getString(R.string.notify_teachers_unmarked_text,
                data["date"]?.let { Dates.shown(it) }.orEmpty()), data["class"].orEmpty())
            "class_behind" -> shown(QUIET, R.string.notify_class_behind, c.getString(R.string.notify_class_behind_text,
                data["students"]?.toIntOrNull() ?: 0, data["teachers"]?.toIntOrNull() ?: 0, data["oldest"]?.let { Dates.shown(it) }.orEmpty()),
                data["class"].orEmpty())
            "class_due" -> shown(IMPORTANT, R.string.notify_class_due, data["title"].orEmpty(), data["class"].orEmpty())
            "class_approval" -> shown(QUIET, R.string.notify_class_approval, data["title"].orEmpty(), data["class"].orEmpty())
            // Asking to be excused, and its answer; a class's day changed (owner, 2026-12-03).
            "class_excuse_asked" -> shown(IMPORTANT, R.string.notify_class_excuse_asked, c.getString(R.string.notify_class_excuse_asked_text,
                data["who"].orEmpty(), data["date"]?.let { Dates.shown(it) }.orEmpty(), data["reason"].orEmpty()), data["class"].orEmpty())
            "class_excuse_answered" -> shown(IMPORTANT, if (data["accepted"] == "yes") R.string.notify_class_excuse_accepted else R.string.notify_class_excuse_declined,
                listOf(data["date"]?.let { Dates.shown(it) }.orEmpty(), data["answer"].orEmpty()).filter { it.isNotBlank() }.joinToString(". "), data["class"].orEmpty())
            "class_changed" -> shown(IMPORTANT, when (data["change"]) {
                "moved" -> R.string.notify_class_moved
                "extra" -> R.string.notify_class_extra
                else -> R.string.notify_class_cancelled
            }, listOf(data["date"]?.let { Dates.shown(it) }.orEmpty(), data["toDate"]?.takeIf { it.isNotBlank() }?.let { c.getString(R.string.notify_class_moved_to,
                Dates.shown(it), data["from"].orEmpty()) }.orEmpty(), data["reason"].orEmpty()).filter { it.isNotBlank() }.joinToString(". "), data["class"].orEmpty())
            "change_answered" -> shown(QUIET, if (approved) R.string.notify_change_approved else R.string.notify_change_not_approved, orgName)
            // "New notice from the Hingaa committee" / "Day 5: ... Posted by Mohamed Nahil."
            // Quizzes (owner, 2026-12-28): questions open, time is up, results are out.
            "quiz_open" -> shown(IMPORTANT, R.string.notify_quiz_open, c.resources.getQuantityString(R.plurals.notify_quiz_open_text,
                data["count"]?.toIntOrNull() ?: 1, data["count"]?.toIntOrNull() ?: 1, data["title"].orEmpty()))
            "quiz_closed" -> shown(IMPORTANT, R.string.notify_quiz_closed, c.getString(R.string.notify_quiz_closed_text, data["title"].orEmpty()))
            "quiz_results" -> shown(IMPORTANT, R.string.notify_quiz_results, c.getString(R.string.notify_quiz_results_text, data["title"].orEmpty()))
            "notice_posted" -> shown(IMPORTANT, R.string.notify_notice_posted, c.getString(R.string.notify_notice_posted_text, data["title"].orEmpty(), who),
                data["group"]?.ifBlank { null } ?: orgName)
            else -> if (data["kind"].orEmpty().startsWith("task_")) taskWords(c, data, org, orgName) else null
        }
    }

    /**
     * A task's notification (owner, 2026-12-18): the task's title, with who and its date where it matters. Each answer by a
     * different person is its own notification, so one never hides another.
     */
    private fun taskWords(c: Context, data: Map<String, String>, org: String, orgName: String): Shown? {
        val title = data["title"].orEmpty()
        val who = data["who"].orEmpty()
        val due = data["due"]?.ifBlank { null }?.let { c.getString(R.string.tasks_due, Dates.shown(it)) }
        val status = data["status"].orEmpty()
        fun withDue() = listOfNotNull(title, due).joinToString(". ")
        val (channel, head, text) = when (data["kind"]) {
            "task_given" -> Triple(IMPORTANT, c.getString(R.string.notify_task_given, who), withDue())
            "task_changed" -> Triple(QUIET, c.getString(R.string.notify_task_changed), withDue())
            "task_cancelled" -> Triple(QUIET, c.getString(R.string.notify_task_cancelled), title)
            "task_answered" -> Triple(IMPORTANT, "$who: " + c.getString(taskStatusWords(status)), title)
            "task_decided" -> Triple(IMPORTANT, c.getString(when (status) {
                WorkTask.DONE -> R.string.notify_task_approved
                WorkTask.RETURNED -> R.string.notify_task_returned
                else -> R.string.notify_task_time_answered
            }), withDue())
            "task_comment" -> Triple(QUIET, c.getString(R.string.notify_task_comment, who), title)
            "task_reminded" -> Triple(IMPORTANT, c.getString(R.string.notify_task_reminded, who), withDue())
            "task_due" -> Triple(IMPORTANT, c.getString(R.string.notify_task_due), title)
            "task_late" -> Triple(IMPORTANT, c.getString(R.string.notify_task_late), withDue())
            "task_late_giver" -> Triple(QUIET, c.getString(R.string.notify_task_late_giver, who), withDue())
            "task_escalated" -> Triple(QUIET, c.getString(R.string.notify_task_escalated, data["group"].orEmpty()),
                listOfNotNull("$who: $title", due).joinToString(". "))
            else -> return null
        }
        return Shown(channel, head, text, org, orgName, "${data["kind"]}:${data["id"].orEmpty()}:$who:$status", topic = topicOf(data))
    }

    private fun taskStatusWords(status: String): Int = when (status) {
        WorkTask.ACCEPTED -> R.string.tasks_status_accepted
        WorkTask.DECLINED -> R.string.tasks_status_declined
        WorkTask.WORKING -> R.string.tasks_status_working
        WorkTask.STUCK -> R.string.tasks_status_stuck
        WorkTask.MORE_TIME -> R.string.tasks_status_more_time
        WorkTask.SUBMITTED -> R.string.tasks_status_submitted
        else -> R.string.tasks_status_assigned
    }


    /** Android's notification categories for this app, named in the app's language. */
    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val c = inAppLanguage(context)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannels(listOf(
            NotificationChannel(IMPORTANT, c.getString(R.string.notify_channel_important), NotificationManager.IMPORTANCE_HIGH)
                .apply { description = c.getString(R.string.notify_channel_important_about) },
            NotificationChannel(QUIET, c.getString(R.string.notify_channel_quiet), NotificationManager.IMPORTANCE_LOW)
                .apply { description = c.getString(R.string.notify_channel_quiet_about) }
        ))
    }

    fun show(context: Context, shown: Shown) {
        if (!allowed(context)) return
        createChannels(context)
        val open = PendingIntent.getActivity(
            context, shown.key.hashCode(),
            Intent(context, MainActivity::class.java).putExtra(EXTRA_ORG, shown.org)
                .putExtra(EXTRA_CLASS, shown.topic.takeIf { it.startsWith("class|") }?.substringAfterLast('|'))
                .putExtra(EXTRA_NOTICE, shown.topic.takeIf { it.startsWith("notice|") }?.substringAfterLast('|'))
                .putExtra(EXTRA_TASK, shown.topic.takeIf { it.startsWith("task|") }?.substringAfterLast('|'))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, shown.channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(shown.title)
            .setContentText(shown.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(shown.text))
            // The organisation's name, for people in more than one.
            .setSubText(shown.orgName.ifBlank { null })
            .setPriority(if (shown.channel == IMPORTANT) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_LOW)
            .setContentIntent(open)
            .setAutoCancel(true)
            // On a locked phone set to hide private content, only that something came, never its words (reviewer,
            // 2026-12-30: notification privacy): messages, money and members' details are the organisation's own.
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(NotificationCompat.Builder(context, shown.channel)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(shown.orgName.ifBlank { context.getString(R.string.app_name) })
                .setContentText(context.getString(R.string.notify_hidden))
                .build())
            .apply {
                // Joined straight from the notification (owner, 2026-12-03), in the meeting's own app.
                if (shown.link.isNotEmpty()) addAction(0, shown.linkLabel, PendingIntent.getActivity(context, shown.key.hashCode() + 1,
                    Intent(Intent.ACTION_VIEW, android.net.Uri.parse(shown.link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            }
            .build()
        runCatching { context.getSystemService(NotificationManager::class.java)?.notify(shown.topic.ifEmpty { null }, shown.key.hashCode(), notification) }
    }

    /** Whether notifications may be shown (Android 13 and newer ask the person once). */
    fun allowed(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Opens the phone's own notification settings for this app, where each kind can be changed. */
    fun openSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= 26) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${context.packageName}"))
        }
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** Texts in the language chosen in the app (a service does not get it by itself on Android 12 and older). */
    fun inAppLanguage(context: Context): Context {
        val chosen = AppCompatDelegate.getApplicationLocales()
        if (chosen.isEmpty) return context
        val config = Configuration(context.resources.configuration).apply { setLocales(LocaleList.forLanguageTags(chosen.toLanguageTags())) }
        return context.createConfigurationContext(config)
    }
}

/** This person's notification choices on this phone (Settings, Notifications; see [NotifyRules]). */
object NotifyChoices {
    private const val PREFS = "notify"

    fun load(context: Context): NotifyRules.Choices {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val off = p.getStringSet("off", emptySet()).orEmpty().flatMap { name ->
            // Classes were one part until 2026-12-26: turned off then, its three parts stay off.
            if (name == "CLASSES") listOf(NotifyRules.Part.CLASS_MINE, NotifyRules.Part.CLASS_EXCUSES, NotifyRules.Part.CLASS_ATTENDANCE)
            else listOfNotNull(NotifyRules.Part.entries.firstOrNull { it.name == name })
        }.toSet()
        return NotifyRules.Choices(off, p.getBoolean("quietOn", false), p.getString("quietFrom", null) ?: "22:00", p.getString("quietTo", null) ?: "07:00")
    }

    fun save(context: Context, choices: NotifyRules.Choices) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putStringSet("off", choices.off.map { it.name }.toSet())
            .putBoolean("quietOn", choices.quietOn).putString("quietFrom", choices.quietFrom).putString("quietTo", choices.quietTo)
            .apply()
    }
}

/** Receives messages from Firebase Cloud Messaging, and keeps this phone's address up to date. */
class NotificationService : FirebaseMessagingService() {
    companion object {
        /** Sent by the helper server to every phone when a new version of the app is published. */
        const val APP_UPDATE = "app_update"
    }

    override fun onNewToken(token: String) = Push.register(token)

    override fun onMessageReceived(message: RemoteMessage) {
        // A new version published (owner, 2026-12-16): read at once, so its notification comes now, not up to half a day
        // later when the phone's own check runs; said once, as that check says it.
        if (message.data["kind"] == APP_UPDATE) { kotlinx.coroutines.runBlocking { AppUpdates.check(this@NotificationService) }; return }
        // A private message reached this phone: the writer sees it delivered now, whether the app is open or not (owner,
        // 2027-01-01: delivered is when the phone has it). Seen stays for when the chat is opened.
        if (message.data["kind"] == "message_private") markDelivered(message.data["org"].orEmpty(), message.data["id"].orEmpty())
        val shown = Notifications.words(this, message.data) ?: return
        val now = java.text.SimpleDateFormat("HH:mm", java.util.Locale.ROOT).format(java.util.Date())
        when (NotifyRules.how(message.data["kind"].orEmpty(), message.data["date"].orEmpty(), shown.channel == Notifications.IMPORTANT,
            NotifyChoices.load(this), now, Conditions.today())) {
            NotifyRules.How.NOT_SHOWN -> Unit
            NotifyRules.How.QUIET -> Notifications.show(this, shown.copy(channel = Notifications.QUIET))
            NotifyRules.How.LOUD -> Notifications.show(this, shown)
        }
    }

    /** Marks [conversation] delivered for the person signed in on this phone; quietly nothing when it cannot. */
    private fun markDelivered(org: String, conversation: String) {
        val user = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser ?: return
        val email = user.email?.lowercase() ?: return
        if (org.isBlank() || conversation.isBlank()) return
        kotlinx.coroutines.runBlocking {
            kotlinx.coroutines.withTimeoutOrNull(10_000) {
                mv.mns.ngo.data.MessagesSource().markDelivered(org, conversation, email, mv.mns.ngo.data.Actor(user.uid, email))
            }
        }
    }
}
