package io.github.dakingeman.browserlab

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import org.mozilla.geckoview.WebNotification
import org.mozilla.geckoview.WebNotificationDelegate

/**
 * R260: notifications from sites you allowed (Perms.NOTIFY) as Android's own notifications. Selecting one opens the site.
 * They only come while the site's tab is open: Thimble has no push service, and the question says so.
 */
class Notify(private val c: Context) : WebNotificationDelegate {
    private val nm get() = c.getSystemService(NotificationManager::class.java)
    private fun id(n: WebNotification) = (n.tag ?: n.title ?: "").hashCode()

    override fun onShowNotification(n: WebNotification) {
        if (Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) return
        val m = nm ?: return
        m.createNotificationChannel(NotificationChannel(CHANNEL, "From sites", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Notifications from sites you allowed in Thimble" })
        val site = LinkKey.site(n.origin)
        val open = Intent(c, MainActivity::class.java).setAction(Intent.ACTION_VIEW).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .also { i -> n.origin?.takeIf { it.startsWith("http") }?.let { i.data = Uri.parse(it) } }
        val b = Notification.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(n.title?.ifBlank { null } ?: site).setContentText(n.text ?: "").setSubText(site)
            .setContentIntent(PendingIntent.getActivity(c, id(n), open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .setAutoCancel(true)
        if (n.silent) b.setOnlyAlertOnce(true)
        m.notify(id(n), b.build())
    }

    override fun onCloseNotification(n: WebNotification) { nm?.cancel(id(n)) }

    companion object { const val CHANNEL = "sites" }
}
