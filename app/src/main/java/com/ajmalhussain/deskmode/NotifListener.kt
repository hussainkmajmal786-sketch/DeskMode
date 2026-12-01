package com.ajmalhussain.deskmode

import android.app.Notification
import android.app.PendingIntent
import android.graphics.drawable.Drawable
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

data class Notif(
    val key: String,
    val packageName: String,
    val title: String,
    val text: String,
    val postTime: Long,
    val icon: Drawable?,
    val intent: PendingIntent?,
)

/** Mirrors the phone's notifications into the phone island. Access is granted once by the laptop script. */
class NotifListener : NotificationListenerService() {

    override fun onListenerConnected() {
        Desk.init(this)
        Desk.notifListener = this
        publish()
    }

    override fun onListenerDisconnected() {
        if (Desk.notifListener === this) Desk.notifListener = null
        Desk.setNotifications(emptyList(), access = false)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) = publish()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = publish()

    private fun publish() {
        val list = runCatching { activeNotifications?.toList().orEmpty() }.getOrDefault(emptyList())
            .filter { it.isClearable && it.packageName != packageName && (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0 }
            .sortedByDescending { it.postTime }
            .take(20)
            .map { sbn ->
                val extras = sbn.notification.extras
                Notif(
                    key = sbn.key,
                    packageName = sbn.packageName,
                    title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
                        .ifBlank { appLabel(sbn.packageName) },
                    text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty(),
                    postTime = sbn.postTime,
                    icon = runCatching { packageManager.getApplicationIcon(sbn.packageName) }.getOrNull(),
                    intent = sbn.notification.contentIntent,
                )
            }
        Desk.setNotifications(list, access = true)
    }

    private fun appLabel(pkg: String) = runCatching {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)

    fun dismiss(key: String) = runCatching { cancelNotification(key) }
    fun dismissAll() = runCatching { cancelAllNotifications() }
}
