package com.example.tes

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.pm.PackageInfoCompat
import androidx.compose.ui.tooling.preview.Preview
import com.example.tes.ui.theme.TesTheme
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import kotlin.concurrent.thread

private const val API_BASE_URL = "https://hp-tracker-api.hakkullqoull.workers.dev"
private const val PREFS_NAME = "hp_tracker_prefs"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TesTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    TrackerScreen(modifier = Modifier.padding(innerPadding))
                }
            }
        }
    }
}

@Composable
fun TrackerScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    val client = remember { OkHttpClient() }
    val fusedLocationClient = remember { LocationServices.getFusedLocationProviderClient(context) }

    var email by remember { mutableStateOf(prefs.getString("email", "") ?: "") }
    var deviceName by remember { mutableStateOf(prefs.getString("device_name", Build.MODEL) ?: Build.MODEL) }
    var token by remember { mutableStateOf(prefs.getString("token", null)) }
    var statusText by remember { mutableStateOf(if (token != null) "Perangkat sudah terdaftar." else "Belum ada yang terdaftar.") }
    var isLoading by remember { mutableStateOf(false) }
    var updateInfo by remember { mutableStateOf<Triple<String, String, String>?>(null) }

    LaunchedEffect(Unit) {
        thread {
            try {
                val request = Request.Builder()
                    .url("https://hp-tracker-api.hakkullqoull.workers.dev/api/app/version")
                    .get()
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use
                    val json = JSONObject(response.body?.string().orEmpty())
                    val latestCode = json.getLong("latestVersionCode")
                    val latestName = json.getString("latestVersionName")
                    val apkUrl = json.getString("apkUrl")
                    val changelog = json.optString("changelog", "Pembaruan tersedia.")

                    val pkgInfo = context.packageManager.getPackageInfo(context.packageName, 0)
                    val currentCode = PackageInfoCompat.getLongVersionCode(pkgInfo)

                    if (latestCode > currentCode) {
                        (context as? ComponentActivity)?.runOnUiThread {
                            updateInfo = Triple(latestName, apkUrl, changelog)
                        }
                    }
                }
            } catch (_: Exception) {
                // Abaikan jika gagal cek versi atau sedang offline
            }
        }
    }

    fun sendCurrentLocation() {
        val currentToken = token ?: return
        val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

        if (!hasFine && !hasCoarse) {
            statusText = "Izin lokasi belum diberikan."
            return
        }

        isLoading = true
        statusText = "Mengambil lokasi GPS & baterai..."

        val (batteryLevel, isCharging) = getBatteryInfo(context)

        fusedLocationClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
            .addOnSuccessListener { location ->
                if (location == null) {
                    isLoading = false
                    statusText = "Lokasi tidak ditemukan. Pastikan GPS HP aktif."
                    return@addOnSuccessListener
                }

                thread {
                    try {
                        val json = JSONObject().apply {
                            put("latitude", location.latitude)
                            put("longitude", location.longitude)
                            put("battery_level", batteryLevel)
                            put("is_charging", isCharging)
                        }
                        val body = json.toString().toRequestBody("application/json".toMediaType())
                        val request = Request.Builder()
                            .url("$API_BASE_URL/api/location")
                            .addHeader("Authorization", "Bearer $currentToken")
                            .post(body)
                            .build()

                        client.newCall(request).execute().use { response ->
                            val msg = if (response.isSuccessful) {
                                "Terkirim!\nLokasi: ${location.latitude}, ${location.longitude}\nBaterai: $batteryLevel% (${if (isCharging) "Mengecas" else "Tidak mengecas"})"
                            } else {
                                "Gagal kirim (${response.code}): ${response.body?.string()}"
                            }
                            (context as? ComponentActivity)?.runOnUiThread {
                                statusText = msg
                                isLoading = false
                            }
                        }
                    } catch (e: Exception) {
                        (context as? ComponentActivity)?.runOnUiThread {
                            statusText = "Error jaringan: ${e.message}"
                            isLoading = false
                        }
                    }
                }
            }
            .addOnFailureListener { e ->
                isLoading = false
                statusText = "Gagal ambil GPS: ${e.message}"
            }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            sendCurrentLocation()
        } else {
            statusText = "Izin lokasi ditolak oleh pengguna."
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(text = "Find My Phone", style = MaterialTheme.typography.headlineMedium)

        if (token == null) {
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("Email") },
                placeholder = { Text("contoh@gmail.com") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            OutlinedTextField(
                value = deviceName,
                onValueChange = { deviceName = it },
                label = { Text("Nama Perangkat") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Button(
                onClick = {
                    if (email.isBlank() || deviceName.isBlank()) {
                        statusText = "Email dan nama perangkat wajib diisi."
                        return@Button
                    }
                    isLoading = true
                    statusText = "Mendaftarkan perangkat..."
                    thread {
                        try {
                            val json = JSONObject().apply {
                                put("email", email.trim())
                                put("deviceName", deviceName.trim())
                            }
                            val body = json.toString().toRequestBody("application/json".toMediaType())
                            val request = Request.Builder()
                                .url("$API_BASE_URL/api/devices/register")
                                .post(body)
                                .build()

                            client.newCall(request).execute().use { response ->
                                val respText = response.body?.string().orEmpty()
                                if (response.isSuccessful) {
                                    val respJson = JSONObject(respText)
                                    val newToken = respJson.getString("token")
                                    prefs.edit()
                                        .putString("token", newToken)
                                        .putString("email", email.trim())
                                        .putString("device_name", deviceName.trim())
                                        .apply()
                                    (context as? ComponentActivity)?.runOnUiThread {
                                        token = newToken
                                        statusText = "Berhasil terdaftar sebagai $deviceName!"
                                        isLoading = false
                                    }
                                } else {
                                    (context as? ComponentActivity)?.runOnUiThread {
                                        statusText = "Gagal daftar (${response.code}): $respText"
                                        isLoading = false
                                    }
                                }
                            }
                        } catch (e: Exception) {
                            (context as? ComponentActivity)?.runOnUiThread {
                                statusText = "Error jaringan: ${e.message}"
                                isLoading = false
                            }
                        }
                    }
                },
                enabled = !isLoading,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Daftarkan Perangkat")
            }
        } else {
            Text(text = "Perangkat: $deviceName", style = MaterialTheme.typography.titleMedium)
            Text(text = "Email: $email", style = MaterialTheme.typography.bodyMedium)

            Button(
                onClick = {
                    val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                    val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                    if (hasFine || hasCoarse) {
                        sendCurrentLocation()
                    } else {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    }
                },
                enabled = !isLoading,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Kirim Lokasi & Baterai Sekarang")
            }

            OutlinedButton(
                onClick = {
                    val currentToken = token
                    isLoading = true
                    statusText = "Menghapus perangkat lama dari server..."
                    thread {
                        try {
                            if (currentToken != null) {
                                val request = Request.Builder()
                                    .url("$API_BASE_URL/api/devices/me")
                                    .addHeader("Authorization", "Bearer $currentToken")
                                    .delete()
                                    .build()
                                client.newCall(request).execute().close()
                            }
                            prefs.edit().clear().apply()
                            (context as? ComponentActivity)?.runOnUiThread {
                                token = null
                                statusText = "Perangkat lama dihapus. Silakan daftar ulang."
                                isLoading = false
                            }
                        } catch (e: Exception) {
                            (context as? ComponentActivity)?.runOnUiThread {
                                statusText = "Gagal hapus di server (cek internet): ${e.message}"
                                isLoading = false
                            }
                        }
                    }
                },
                enabled = !isLoading,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Ganti Akun / Daftar Ulang")
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(text = "Status:\n$statusText", style = MaterialTheme.typography.bodyMedium)
    }

updateInfo?.let { (latestName, apkUrl, changelog) ->
        AlertDialog(
            onDismissRequest = { updateInfo = null },
            title = { Text("Update Tersedia (v$latestName)") },
            text = { Text(changelog) },
            confirmButton = {
                Button(onClick = {
                    updateInfo = null
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(apkUrl))
                    context.startActivity(intent)
                }) {
                    Text("Download Update")
                }
            },
            dismissButton = {
                TextButton(onClick = { updateInfo = null }) {
                    Text("Santai dulu")
                }
            }
        )
    }
}

private fun getBatteryInfo(context: Context): Pair<Int, Boolean> {
    val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
    val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 0

    val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

    return Pair(pct, isCharging)
}

@Preview(showBackground = true)
@Composable
fun TrackerScreenPreview() {
    TesTheme() {
        TrackerScreen()
    }
}