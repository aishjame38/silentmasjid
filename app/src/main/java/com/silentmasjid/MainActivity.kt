package com.silentmasjid

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.android.material.button.MaterialButton
import com.google.android.material.slider.Slider
import com.google.android.material.switchmaterial.SwitchMaterial

class MainActivity : AppCompatActivity() {
    private lateinit var statusText: TextView
    private lateinit var locationText: TextView
    private lateinit var radiusLabel: TextView

    private val locationPermission = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            Toast.makeText(this, "Location permission granted", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "Location permission is required", Toast.LENGTH_LONG).show()
        }
        updateStatus()
    }

    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { updateStatus() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusText = findViewById(R.id.status)
        locationText = findViewById(R.id.locationText)
        radiusLabel = findViewById(R.id.radiusLabel)

        val setLocationButton = findViewById<MaterialButton>(R.id.setLocationButton)
        val permissionButton = findViewById<MaterialButton>(R.id.permissionButton)
        val enabledSwitch = findViewById<SwitchMaterial>(R.id.enabledSwitch)
        val radiusSlider = findViewById<Slider>(R.id.radiusSlider)

        enabledSwitch.isChecked = Preferences.isEnabled(this)
        radiusSlider.value = Preferences.getRadius(this).coerceIn(50f, 500f)
        radiusLabel.text = "Silence radius: ${radiusSlider.value.toInt()} m"

        setLocationButton.setOnClickListener { saveCurrentLocation() }

        radiusSlider.addOnChangeListener { _, value, fromUser ->
            radiusLabel.text = "Silence radius: ${value.toInt()} m"
            if (fromUser) {
                Preferences.setRadius(this, value)
                if (Preferences.isEnabled(this)) GeofenceManager.add(this)
            }
        }

        enabledSwitch.setOnCheckedChangeListener { _, checked ->
            if (checked && Preferences.getLocation(this) == null) {
                enabledSwitch.isChecked = false
                Toast.makeText(this, "Set the mosque location first", Toast.LENGTH_LONG).show()
                return@setOnCheckedChangeListener
            }
            Preferences.setEnabled(this, checked)
            if (checked) {
                GeofenceManager.add(this)
            } else {
                GeofenceManager.remove(this)
                GeofenceManager.restoreSilentMode(this)
            }
            updateStatus()
        }

        permissionButton.setOnClickListener { openPermissions() }
        updateStatus()
    }

    override fun onResume() {
        super.onResume()
        updateStatus()
    }

    private fun saveCurrentLocation() {
        val fineGranted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!fineGranted && !coarseGranted) {
            locationPermission.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
            return
        }

        val client = LocationServices.getFusedLocationProviderClient(this)
        val token = CancellationTokenSource()
        try {
            client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, token.token)
                .addOnSuccessListener { location ->
                    if (location == null) {
                        Toast.makeText(this, "Could not get your location", Toast.LENGTH_LONG).show()
                        return@addOnSuccessListener
                    }
                    Preferences.setLocation(this, location.latitude, location.longitude)
                    locationText.text =
                        "Saved: ${"%.5f".format(location.latitude)}, ${"%.5f".format(location.longitude)}"
                    if (Preferences.isEnabled(this)) GeofenceManager.add(this)
                    updateStatus()
                }
                .addOnFailureListener {
                    Toast.makeText(this, "Could not get your location", Toast.LENGTH_LONG).show()
                }
        } catch (error: SecurityException) {
            Toast.makeText(this, "Location permission is required", Toast.LENGTH_LONG).show()
        }
    }

    private fun openPermissions() {
        val notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
            !notificationManager.isNotificationPolicyAccessGranted
        ) {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) {
            startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:$packageName")
                )
            )
            Toast.makeText(
                this,
                "Choose Location > Allow all the time",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        Toast.makeText(this, "All required permissions are granted", Toast.LENGTH_SHORT).show()
    }

    private fun updateStatus() {
        val location = Preferences.getLocation(this)
        if (location != null) {
            locationText.text =
                "Saved: ${"%.5f".format(location.first)}, ${"%.5f".format(location.second)}"
        } else {
            locationText.text = "No mosque location saved"
        }

        val notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val dndGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
            notificationManager.isNotificationPolicyAccessGranted
        val fineGranted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val backgroundGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_BACKGROUND_LOCATION
            ) == PackageManager.PERMISSION_GRANTED)

        statusText.text = when {
            !fineGranted -> "Location permission needed"
            !dndGranted -> "Do Not Disturb permission needed"
            !backgroundGranted -> "Allow location all the time"
            Preferences.isEnabled(this) && location != null -> "Active — your phone will be silent near the mosque"
            location == null -> "Set the mosque location to begin"
            else -> "Automatic silent mode is off"
        }
    }
}
