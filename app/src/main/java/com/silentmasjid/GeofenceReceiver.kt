package com.silentmasjid

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent

class GeofenceReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!Preferences.isEnabled(context)) return
        val event = GeofencingEvent.fromIntent(intent) ?: return
        if (event.hasError()) return

        val transition = event.geofenceTransition
        if (transition == Geofence.GEOFENCE_TRANSITION_ENTER) {
            val notificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                notificationManager.isNotificationPolicyAccessGranted &&
                !Preferences.isInside(context)
            ) {
                val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                Preferences.setPreviousRingerMode(context, audioManager.ringerMode)
                Preferences.setPreviousDndFilter(
                    context,
                    notificationManager.currentInterruptionFilter
                )
                notificationManager.setInterruptionFilter(
                    NotificationManager.INTERRUPTION_FILTER_NONE
                )
                Preferences.setInside(context, true)
            }
        } else if (transition == Geofence.GEOFENCE_TRANSITION_EXIT) {
            val notificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                notificationManager.isNotificationPolicyAccessGranted &&
                Preferences.isInside(context)
            ) {
                val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                notificationManager.setInterruptionFilter(
                    Preferences.getPreviousDndFilter(context)
                )
                audioManager.ringerMode = Preferences.getPreviousRingerMode(context)
                Preferences.setInside(context, false)
            }
        }
    }
}
