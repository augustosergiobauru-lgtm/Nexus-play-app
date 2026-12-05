package app.opentv

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal data class NexusAgendaReminder(
    val userId: String,
    val channelId: String,
    val channelName: String,
    val title: String,
    val start: Long,
    val end: Long,
    val fired: Boolean = false,
) {
    val key: String get() = "$userId:$channelId:$start"
}

internal object NexusAgendaSignals {
    data class Alert(val reminder: NexusAgendaReminder, val arrivedAt: Long = System.currentTimeMillis())
    val alert = MutableStateFlow<Alert?>(null)
    val requestedChannel = MutableStateFlow<String?>(null)

    fun openChannel(id: String) { requestedChannel.value = id }
    fun dismissAlert() { alert.value = null }
}

/** One-off programme favourites are private to this installation and account. */
internal object NexusAgendaReminders {
    private const val FILE = "nexus_agenda_reminders"
    private const val ITEMS = "items"
    private const val ACTIVE = "active_user"
    const val NOTICE_SECONDS = 5 * 60L
    const val ACTION_FIRE = "app.opentv.nexus.agenda.FIRE"

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    @Synchronized
    fun forUser(context: Context, userId: String): List<NexusAgendaReminder> =
        read(context).filter { it.userId == userId }.sortedBy { it.start }

    @Synchronized
    fun activeUser(context: Context): String? = prefs(context).getString(ACTIVE, null)

    @Synchronized
    fun activate(context: Context, userId: String) {
        prefs(context).edit().putString(ACTIVE, userId).commit()
        val now = System.currentTimeMillis() / 1000
        read(context).filter { it.userId == userId && !it.fired && it.start > now }
            .forEach { schedule(context, it) }
    }

    @Synchronized
    fun deactivate(context: Context, userId: String) {
        forUser(context, userId).forEach { cancel(context, it) }
        if (activeUser(context) == userId) prefs(context).edit().remove(ACTIVE).commit()
        NexusAgendaSignals.dismissAlert()
        NexusAgendaSignals.requestedChannel.value = null
    }

    @Synchronized
    fun toggle(context: Context, reminder: NexusAgendaReminder): Boolean {
        val all = read(context).toMutableList()
        val existing = all.firstOrNull { it.key == reminder.key }
        if (existing != null) {
            all.remove(existing)
            if (write(context, all)) cancel(context, existing)
            return false
        }
        if (reminder.start <= System.currentTimeMillis() / 1000) return false
        all.add(reminder)
        if (!write(context, all)) return false
        if (activeUser(context) == reminder.userId) schedule(context, reminder)
        return true
    }

    @Synchronized
    fun fire(context: Context, userId: String, channelId: String, start: Long): NexusAgendaReminder? {
        if (activeUser(context) != userId) return null
        val all = read(context).toMutableList()
        val index = all.indexOfFirst { it.userId == userId && it.channelId == channelId && it.start == start }
        if (index < 0) return null
        val reminder = all[index]
        val now = System.currentTimeMillis() / 1000
        if (reminder.fired || now >= reminder.end || now < reminder.start - NOTICE_SECONDS - 60) return null
        all[index] = reminder.copy(fired = true)
        return if (write(context, all)) reminder else null
    }

    private fun read(context: Context): List<NexusAgendaReminder> = runCatching {
        val array = JSONArray(prefs(context).getString(ITEMS, "[]"))
        (0 until array.length()).map { i ->
            val value = array.getJSONObject(i)
            NexusAgendaReminder(
                value.getString("user"), value.getString("channel"), value.getString("channel_name"),
                value.getString("title"), value.getLong("start"), value.getLong("end"), value.optBoolean("fired"),
            )
        }
    }.getOrDefault(emptyList())

    private fun write(context: Context, reminders: List<NexusAgendaReminder>): Boolean {
        val data = JSONArray()
        reminders.filter { it.end > System.currentTimeMillis() / 1000 }.forEach { reminder ->
            data.put(JSONObject().put("user", reminder.userId).put("channel", reminder.channelId)
                .put("channel_name", reminder.channelName).put("title", reminder.title)
                .put("start", reminder.start).put("end", reminder.end).put("fired", reminder.fired))
        }
        return prefs(context).edit().putString(ITEMS, data.toString()).commit()
    }

    private fun alarmIntent(context: Context, reminder: NexusAgendaReminder) =
        Intent(context, NexusAgendaAlarmReceiver::class.java).apply {
            action = ACTION_FIRE
            data = Uri.parse("nexusagenda://reminder/${reminder.userId}/${reminder.channelId}/${reminder.start}")
            putExtra("user", reminder.userId)
            putExtra("channel", reminder.channelId)
            putExtra("start", reminder.start)
        }

    private fun pending(context: Context, reminder: NexusAgendaReminder) = PendingIntent.getBroadcast(
        context, 0, alarmIntent(context, reminder), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun schedule(context: Context, reminder: NexusAgendaReminder) {
        val now = System.currentTimeMillis()
        val at = (reminder.start - NOTICE_SECONDS) * 1000
        if (reminder.start * 1000 <= now) return
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = pending(context, reminder)
        runCatching {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarm.canScheduleExactAlarms()) {
                alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.coerceAtLeast(now + 1000), intent)
            } else {
                alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.coerceAtLeast(now + 1000), intent)
            }
        }.onFailure {
            runCatching { alarm.set(AlarmManager.RTC_WAKEUP, at.coerceAtLeast(now + 1000), intent) }
        }
    }

    private fun cancel(context: Context, reminder: NexusAgendaReminder) {
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarm.cancel(pending(context, reminder))
        NotificationManagerCompat.from(context).cancel(reminder.key.hashCode() and Int.MAX_VALUE)
    }
}

/** Posts a reminder even if the process was killed; boot restores the pending alarms. */
class NexusAgendaAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            NexusAgendaReminders.activeUser(context)?.let { NexusAgendaReminders.activate(context, it) }
            return
        }
        if (intent.action != NexusAgendaReminders.ACTION_FIRE) return
        val user = intent.getStringExtra("user") ?: return
        val channel = intent.getStringExtra("channel") ?: return
        val reminder = NexusAgendaReminders.fire(context, user, channel, intent.getLongExtra("start", -1)) ?: return
        NexusAgendaSignals.alert.value = NexusAgendaSignals.Alert(reminder)
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26 && manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Agenda Nexus Play", NotificationManager.IMPORTANCE_HIGH))
        }
        val launch = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            data = Uri.parse("nexusagenda://watch/${reminder.userId}/${reminder.channelId}/${reminder.start}")
            putExtra(MainActivity.EXTRA_NEXUS_CHANNEL_ID, reminder.channelId)
        }
        val click = PendingIntent.getActivity(context, 0, launch, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val begins = if (System.currentTimeMillis() / 1000 >= reminder.start) "Começando agora" else "Começa em 5 minutos"
        val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(reminder.start * 1000))
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle("${reminder.title} • $begins")
            .setContentText("${reminder.channelName} às $time")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(click)
            .addAction(0, "Assistir canal", click)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(reminder.key.hashCode() and Int.MAX_VALUE, notification) }
    }

    companion object { private const val CHANNEL_ID = "nexus_agenda" }
}
