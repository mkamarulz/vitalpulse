package com.example.notifications

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.ClinicAppointment
import com.example.data.model.Medication
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

object ReminderScheduler {
    const val CHANNEL_APPOINTMENTS = "vitalpulse_appointments"
    const val CHANNEL_MEDICATIONS = "vitalpulse_medications"
    const val EXTRA_TITLE = "extra_title"
    const val EXTRA_MESSAGE = "extra_message"
    const val EXTRA_CHANNEL = "extra_channel"
    const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    const val EXTRA_REPEAT_DAILY = "extra_repeat_daily"
    const val EXTRA_ALARM_KEY = "extra_alarm_key"
    const val EXTRA_HOUR = "extra_hour"
    const val EXTRA_MINUTE = "extra_minute"

    private const val PREFS_NAME = "vitalpulse_reminders_cache"
    private const val KEY_ALARMS = "scheduled_alarms_json"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val apptChannel = NotificationChannel(
                CHANNEL_APPOINTMENTS,
                context.getString(R.string.channel_appointments_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.channel_appointments_desc)
            }
            val medChannel = NotificationChannel(
                CHANNEL_MEDICATIONS,
                context.getString(R.string.channel_medications_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.channel_medications_desc)
            }
            manager.createNotificationChannel(apptChannel)
            manager.createNotificationChannel(medChannel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else true
    }

    fun scheduleAppointmentReminder(context: Context, appointment: ClinicAppointment) {
        ensureChannels(context)
        val key = "appt_${appointment.id}"
        if (!appointment.reminderEnabled || appointment.status != "UPCOMING") {
            cancelReminder(context, key)
            return
        }
        val triggerAt = appointment.appointmentAtMillis - (appointment.reminderMinutesBefore * 60_000L)
        if (triggerAt <= System.currentTimeMillis()) {
            cancelReminder(context, key)
            return
        }
        val title = "Clinic Reminder: ${appointment.title}"
        val mins = appointment.reminderMinutesBefore
        val whenText = when {
            mins <= 0L -> "Starting now"
            mins < 60L -> "In $mins min"
            mins % 1440L == 0L -> "In ${mins / 1440L} day(s)"
            mins % 60L == 0L -> "In ${mins / 60L} hour(s)"
            else -> "In $mins min"
        }
        val message = "$whenText at ${appointment.clinicName}" +
            (appointment.doctorName?.takeIf { it.isNotBlank() }?.let { " with $it" } ?: "")

        scheduleAlarm(
            context = context,
            key = key,
            triggerAtMillis = triggerAt,
            title = title,
            message = message,
            channelId = CHANNEL_APPOINTMENTS,
            repeatDaily = false,
            hour = -1,
            minute = -1,
        )
    }

    fun scheduleMedicationReminder(context: Context, medication: Medication) {
        ensureChannels(context)
        val key = "med_${medication.id}"
        if (!medication.reminderEnabled || !medication.active) {
            cancelReminder(context, key)
            return
        }
        val minutes = medication.scheduledTimeMinutes.toInt().coerceIn(0, 1439)
        val hour = minutes / 60
        val minute = minutes % 60
        val nextTrigger = nextDailyTriggerMillis(hour, minute)
        scheduleAlarm(
            context = context,
            key = key,
            triggerAtMillis = nextTrigger,
            title = "Medication: ${medication.name}",
            message = "Scheduled dose (${medication.dosage}) at ${medication.scheduledTimeLabel}. Tap to log.",
            channelId = CHANNEL_MEDICATIONS,
            repeatDaily = true,
            hour = hour,
            minute = minute,
        )
    }

    fun nextDailyTriggerMillis(hour: Int, minute: Int): Long {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= System.currentTimeMillis() + 5_000L) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }

    fun scheduleAlarm(
        context: Context,
        key: String,
        triggerAtMillis: Long,
        title: String,
        message: String,
        channelId: String,
        repeatDaily: Boolean,
        hour: Int,
        minute: Int,
    ) {
        val notificationId = key.hashCode() and 0x7FFFFFFF
        val intent = Intent(context, ReminderBroadcastReceiver::class.java).apply {
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_MESSAGE, message)
            putExtra(EXTRA_CHANNEL, channelId)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(EXTRA_REPEAT_DAILY, repeatDaily)
            putExtra(EXTRA_ALARM_KEY, key)
            putExtra(EXTRA_HOUR, hour)
            putExtra(EXTRA_MINUTE, minute)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        // Use Play-policy-friendly setAndAllowWhileIdle (requires no special exact-alarm permission)
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
        persistAlarmMetadata(context, key, triggerAtMillis, title, message, channelId, repeatDaily, hour, minute)
    }

    fun cancelReminder(context: Context, key: String) {
        val notificationId = key.hashCode() and 0x7FFFFFFF
        val intent = Intent(context, ReminderBroadcastReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (pendingIntent != null) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
        removePersistedAlarm(context, key)
    }

    fun sendInstantNotification(
        context: Context,
        notificationId: Int,
        channelId: String,
        title: String,
        message: String,
    ) {
        ensureChannels(context)
        if (!hasNotificationPermission(context)) return
        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            notificationId,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (_: SecurityException) {
            // Permission revoked at runtime
        }
    }

    fun rescheduleAllFromCache(context: Context) {
        ensureChannels(context)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_ALARMS, null) ?: return
        val now = System.currentTimeMillis()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val key = obj.getString("key")
                val repeatDaily = obj.optBoolean("repeatDaily", false)
                val hour = obj.optInt("hour", -1)
                val minute = obj.optInt("minute", -1)
                val triggerAt = if (repeatDaily && hour in 0..23 && minute in 0..59) {
                    nextDailyTriggerMillis(hour, minute)
                } else {
                    obj.getLong("triggerAtMillis")
                }
                if (triggerAt > now) {
                    scheduleAlarm(
                        context = context,
                        key = key,
                        triggerAtMillis = triggerAt,
                        title = obj.getString("title"),
                        message = obj.getString("message"),
                        channelId = obj.getString("channelId"),
                        repeatDaily = repeatDaily,
                        hour = hour,
                        minute = minute,
                    )
                }
            }
        } catch (_: Exception) {
            // Ignore corrupted cache
        }
    }

    private fun persistAlarmMetadata(
        context: Context,
        key: String,
        triggerAtMillis: Long,
        title: String,
        message: String,
        channelId: String,
        repeatDaily: Boolean,
        hour: Int,
        minute: Int,
    ) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val current = try {
            JSONArray(prefs.getString(KEY_ALARMS, "[]") ?: "[]")
        } catch (_: Exception) {
            JSONArray()
        }
        val next = JSONArray()
        for (i in 0 until current.length()) {
            val obj = current.optJSONObject(i) ?: continue
            if (obj.optString("key") != key) next.put(obj)
        }
        next.put(
            JSONObject().apply {
                put("key", key)
                put("triggerAtMillis", triggerAtMillis)
                put("title", title)
                put("message", message)
                put("channelId", channelId)
                put("repeatDaily", repeatDaily)
                put("hour", hour)
                put("minute", minute)
            }
        )
        prefs.edit().putString(KEY_ALARMS, next.toString()).apply()
    }

    private fun removePersistedAlarm(context: Context, key: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val current = try {
            JSONArray(prefs.getString(KEY_ALARMS, "[]") ?: "[]")
        } catch (_: Exception) {
            return
        }
        val next = JSONArray()
        for (i in 0 until current.length()) {
            val obj = current.optJSONObject(i) ?: continue
            if (obj.optString("key") != key) next.put(obj)
        }
        prefs.edit().putString(KEY_ALARMS, next.toString()).apply()
    }
}
