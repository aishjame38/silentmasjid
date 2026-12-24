package com.silentmasjid

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.app.NotificationManager
import android.media.AudioManager
import androidx.core.content.ContextCompat
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingClient
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices

object GeofenceManager {
    const val GEOFENCE_ID = "silent_masjid"

    fun pendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, GeofenceReceiver::class.java)
        return PendingIntent.getBroadcast(
            context,
            1001,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
    }

    fun add(context: Context): Exception? {
        if (!Preferences.isEnabled(context)) return null
        val location = Preferences.getLocation(context) ?: return null
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) return SecurityException("Fine location permission is required")

        val radius = Preferences.getRadius(context)
        val geofence = Geofence.Builder()
            .setRequestId(GEOFENCE_ID)
            .setCircularRegion(location.first, location.second, radius)
            .setExpirationDuration(Geofence.NEVER_EXPIRE)
            .setTransitionTypes(
                Geofence.GEOFENCE_TRANSITION_ENTER or Geofence.GEOFENCE_TRANSITION_EXIT
            )
            .build()

        val request = GeofencingRequest.Builder()
            .setInitialTrigger(GeofencingRequest.INITIAL_TRIGGER_ENTER)
            .addGeofence(geofence)
            .build()

        var failure: Exception? = null
        try {
            LocationServices.getGeofencingClient(context)
                .addGeofences(request, pendingIntent(context))
                .addOnFailureListener { failure = Exception(it.message) }
        } catch (error: SecurityException) {
            failure = error
        }
        return failure
    }

    fun remove(context: Context) {
        LocationServices.getGeofencingClient(context)
            .removeGeofences(pendingIntent(context))
    }

    fun restoreSilentMode(context: Context) {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M &&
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
