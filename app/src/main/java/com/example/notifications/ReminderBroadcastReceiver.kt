package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class ReminderBroadcastReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra(ReminderScheduler.EXTRA_TITLE) ?: "VitalPulse Reminder"
        val message = intent.getStringExtra(ReminderScheduler.EXTRA_MESSAGE) ?: "Check your health log."
        val channel = intent.getStringExtra(ReminderScheduler.EXTRA_CHANNEL)
            ?: ReminderScheduler.CHANNEL_APPOINTMENTS
        val notificationId = intent.getIntExtra(
            ReminderScheduler.EXTRA_NOTIFICATION_ID,
            (System.currentTimeMillis() and 0x7FFFFFFF).toInt(),
        )
        ReminderScheduler.sendInstantNotification(context, notificationId, channel, title, message)

        val repeatDaily = intent.getBooleanExtra(ReminderScheduler.EXTRA_REPEAT_DAILY, false)
        val key = intent.getStringExtra(ReminderScheduler.EXTRA_ALARM_KEY)
        val hour = intent.getIntExtra(ReminderScheduler.EXTRA_HOUR, -1)
        val minute = intent.getIntExtra(ReminderScheduler.EXTRA_MINUTE, -1)
        if (repeatDaily && !key.isNullOrBlank() && hour in 0..23 && minute in 0..59) {
            ReminderScheduler.scheduleAlarm(
                context = context,
                key = key,
                triggerAtMillis = ReminderScheduler.nextDailyTriggerMillis(hour, minute),
                title = title,
                message = message,
                channelId = channel,
                repeatDaily = true,
                hour = hour,
                minute = minute,
            )
        }
    }
}
