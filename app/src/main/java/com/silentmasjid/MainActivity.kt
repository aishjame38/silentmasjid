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
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

class MainActivity : AppCompatActivity() {
    private val mosqueSearchExecutor: Executor = Executors.newSingleThreadExecutor()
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
        val useCurrentLocationButton = findViewById<MaterialButton>(R.id.useCurrentLocationButton)
        val permissionButton = findViewById<MaterialButton>(R.id.permissionButton)
        val enabledSwitch = findViewById<SwitchMaterial>(R.id.enabledSwitch)
        val radiusSlider = findViewById<Slider>(R.id.radiusSlider)

        enabledSwitch.isChecked = Preferences.isEnabled(this)
        radiusSlider.value = Preferences.getRadius(this).coerceIn(1f, 500f)
        radiusLabel.text = "Silence radius: ${radiusSlider.value.toInt()} m"

        setLocationButton.setOnClickListener { findNearestMosque() }
        useCurrentLocationButton.setOnClickListener { findNearestMosque(manual = true) }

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

    private fun findNearestMosque(manual: Boolean = false) {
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
                    if (manual) {
                        Preferences.setLocation(this, location.latitude, location.longitude)
                        locationText.text =
                            "Saved at your location: ${"%.5f".format(location.latitude)}, ${"%.5f".format(location.longitude)}"
                        enableAutomaticMode()
                        GeofenceManager.add(this)
                        updateStatus()
                        Toast.makeText(this, "Mosque location saved here", Toast.LENGTH_SHORT).show()
                    } else {
                        searchNearestMosque(location.latitude, location.longitude)
                    }
                }
                .addOnFailureListener {
                    Toast.makeText(this, "Could not get your location", Toast.LENGTH_LONG).show()
                }
        } catch (error: SecurityException) {
            Toast.makeText(this, "Location permission is required", Toast.LENGTH_LONG).show()
        }
    }

    private data class MosqueResult(
        val name: String?,
        val latitude: Double,
        val longitude: Double,
        val distanceMeters: Double
    )

    private fun searchNearestMosque(currentLatitude: Double, currentLongitude: Double) {
        Toast.makeText(this, "Searching for nearest mosque...", Toast.LENGTH_SHORT).show()

        mosqueSearchExecutor.execute {
            try {
                val latDelta = 0.018
                val lonDelta = 0.018
                val south = currentLatitude - latDelta
                val west = currentLongitude - lonDelta
                val north = currentLatitude + latDelta
                val east = currentLongitude + lonDelta
                val query = """
                    [out:json][timeout:20];
                    (
                      node["amenity"="place_of_worship"]
                        ($south,$west,$north,$east);
                      way["amenity"="place_of_worship"]
                        ($south,$west,$north,$east);
                      relation["amenity"="place_of_worship"]
                        ($south,$west,$north,$east);
                      node["building"="mosque"]
                        ($south,$west,$north,$east);
                      way["building"="mosque"]
                        ($south,$west,$north,$east);
                      relation["building"="mosque"]
                        ($south,$west,$north,$east);
                      nwr["name"~"masjid|mosque|taqwa|palli|மஸ்ஜித|பள்ளிவாசல்|தஃக்வா",i]
                        ($south,$west,$north,$east);
                      nwr["name:ta"~"masjid|mosque|taqwa|palli|மஸ்ஜித|பள்ளிவாசல்|தஃக்வா",i]
                        ($south,$west,$north,$east);
                      nwr["alt_name"~"masjid|mosque|taqwa|palli|மஸ்ஜித|பள்ளிவாசல்|தஃக்வா",i]
                        ($south,$west,$north,$east);
                    );
                    out center tags;
                """.trimIndent()

                val response = fetchMapResponse(query)

                val mosques = parseMosques(JSONObject(response))
                val nearbyMosques = mosques
                    .map { mosque ->
                        val distance = distanceMeters(
                            currentLatitude,
                            currentLongitude,
                            mosque.latitude,
                            mosque.longitude
                        )
                        MosqueResult(
                            mosque.name,
                            mosque.latitude,
                            mosque.longitude,
                            distance
                        )
                    }
                    .filter { it.distanceMeters <= 2000.0 }
                    .sortedBy { it.distanceMeters }
                    .take(10)

                runOnUiThread {
                    if (nearbyMosques.isEmpty()) {
                        Toast.makeText(
                            this,
                            "No nearby mosques found on the map. Use the manual location button.",
                            Toast.LENGTH_LONG
                        ).show()
                        return@runOnUiThread
                    }

                    val labels = nearbyMosques.mapIndexed { index, mosque ->
                        val name = mosque.name?.takeIf { it.isNotBlank() }
                            ?: "Mosque ${index + 1}"
                        "$name — ${mosque.distanceMeters.toInt()} m"
                    }.toTypedArray()

                    androidx.appcompat.app.AlertDialog.Builder(this)
                        .setTitle("Nearby mosques")
                        .setItems(labels) { _, selectedIndex ->
                            saveMosqueLocation(nearbyMosques[selectedIndex])
                        }
                        .setNegativeButton("Cancel", null)
                        .show()
                }
            } catch (error: Exception) {
                runOnUiThread {
                    Toast.makeText(
                        this,
                        "Could not search map: ${error.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    private fun fetchMapResponse(query: String): String {
        val endpoints = listOf(
            "https://overpass-api.de/api/interpreter",
            "https://overpass.kumi.systems/api/interpreter"
        )
        val failures = mutableListOf<String>()

        for (endpoint in endpoints) {
            var connection: HttpURLConnection? = null
            try {
                connection = URL(endpoint).openConnection() as HttpURLConnection
                connection.connectTimeout = 20_000
                connection.readTimeout = 30_000
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty(
                    "Content-Type",
                    "application/x-www-form-urlencoded; charset=UTF-8"
                )
                connection.setRequestProperty("User-Agent", "SilentMasjid/1.0")
                val body = "data=" + URLEncoder.encode(query, "UTF-8")
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }

                val responseCode = connection.responseCode
                if (responseCode != HttpURLConnection.HTTP_OK) {
                    failures.add("$endpoint returned HTTP $responseCode")
                    continue
                }
                return connection.inputStream.bufferedReader().use { it.readText() }
            } catch (error: Exception) {
                failures.add("$endpoint: ${error.message ?: error.javaClass.simpleName}")
            } finally {
                connection?.disconnect()
            }
        }

        throw IllegalStateException(failures.joinToString("; "))
    }

    private fun saveMosqueLocation(mosque: MosqueResult) {
        Preferences.setLocation(this, mosque.latitude, mosque.longitude)
        val mosqueName = mosque.name?.takeIf { it.isNotBlank() } ?: "Selected mosque"
        locationText.text = "$mosqueName — ${mosque.distanceMeters.toInt()} m away"
        enableAutomaticMode()
        GeofenceManager.add(this)
        updateStatus()
        Toast.makeText(this, "Mosque location saved", Toast.LENGTH_SHORT).show()
    }

    private fun enableAutomaticMode() {
        Preferences.setEnabled(this, true)
        findViewById<SwitchMaterial>(R.id.enabledSwitch).isChecked = true
    }

    private fun parseMosques(json: JSONObject): List<MosqueResult> {
        val elements = json.optJSONArray("elements") ?: return emptyList()
        val mosques = mutableListOf<MosqueResult>()

        for (index in 0 until elements.length()) {
            val element = elements.optJSONObject(index) ?: continue
            val latitude = if (element.has("lat")) {
                element.optDouble("lat", Double.NaN)
            } else {
                element.optJSONObject("center")?.optDouble("lat", Double.NaN) ?: Double.NaN
            }
            val longitude = if (element.has("lon")) {
                element.optDouble("lon", Double.NaN)
            } else {
                element.optJSONObject("center")?.optDouble("lon", Double.NaN) ?: Double.NaN
            }
            if (latitude.isNaN() || longitude.isNaN()) continue

            val tags = element.optJSONObject("tags")
            val nameKeys = listOf("name", "name:en", "name:ta", "alt_name", "official_name")
            val names = nameKeys.mapNotNull { key ->
                tags?.optString(key)?.takeIf { it.isNotBlank() }
            }
            val name = names.firstOrNull()
            val religion = tags?.optString("religion")?.lowercase()
            val denotation = tags?.optString("denomination")?.lowercase()
            val building = tags?.optString("building")?.lowercase()
            val nameText = names.joinToString(" ").lowercase()
            val isMuslim = building == "mosque" ||
                religion == "muslim" ||
                religion == "sunni" ||
                religion == "shia" ||
                denotation?.contains("sunni") == true ||
                denotation?.contains("shia") == true ||
                nameText.contains("mosque") ||
                nameText.contains("masjid") ||
                nameText.contains("jamaat") ||
                nameText.contains("jama'") ||
                nameText.contains("palli") ||
                nameText.contains("taqwa") ||
                nameText.contains("மஸ்ஜித்") ||
                nameText.contains("மஸ்ஜித") ||
                nameText.contains("பள்ளிவாசல்") ||
                nameText.contains("தஃக்வா")
            if (!isMuslim) continue
            mosques.add(MosqueResult(name, latitude, longitude, 0.0))
        }

        return mosques
    }

    private fun distanceMeters(
        firstLatitude: Double,
        firstLongitude: Double,
        secondLatitude: Double,
        secondLongitude: Double
    ): Double {
        val earthRadiusMeters = 6371000.0
        val lat1 = Math.toRadians(firstLatitude)
        val lat2 = Math.toRadians(secondLatitude)
        val deltaLat = Math.toRadians(secondLatitude - firstLatitude)
        val deltaLon = Math.toRadians(secondLongitude - firstLongitude)
        val a = sin(deltaLat / 2).pow(2) +
            cos(lat1) * cos(lat2) * sin(deltaLon / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return earthRadiusMeters * c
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
