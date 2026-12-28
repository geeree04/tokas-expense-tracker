package io.github.geeree04.tokas

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import io.github.geeree04.tokas.screens.TokasModel
import java.time.Instant

/**
 * Android starts this by itself once the person has allowed it, and hands over the notifications
 * of all apps. Everything from an app that was not picked is dropped without reading its text.
 */
class NoticeService : NotificationListenerService() {

    /** Also what was shown while this was not running. What is known already is not added twice. */
    override fun onListenerConnected() {
        activeNotifications.orEmpty().forEach(::onNotificationPosted)
    }

    override fun onNotificationPosted(posted: StatusBarNotification) {
        // Neither a running timer nor the summary of several notifications is a payment.
        val isSummary = posted.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0
        if (posted.isOngoing || isSummary || posted.packageName == packageName) return
        (application as TokasApplication).model.readNotice(posted.packageName) { toNotice(posted) }
    }

    private fun toNotice(posted: StatusBarNotification): TokasModel.Notice {
        val notification = posted.notification
        val extras = notification.extras
        val text = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT)
        return TokasModel.Notice(
            app = appName(posted.packageName),
            title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(),
            text = text?.toString().orEmpty(),
            at = Instant.ofEpochMilli(notification.`when`.takeIf { it > 0 } ?: posted.postTime),
        )
    }
}
