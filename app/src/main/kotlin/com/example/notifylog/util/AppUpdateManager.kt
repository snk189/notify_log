package com.example.notifylog.util

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.text.format.Formatter
import android.util.Log
import android.widget.Toast
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

object AppUpdateManager {

    private const val TAG = "AppUpdateManager"
    const val DEFAULT_HTTP_PORT = 8085
    const val UDP_BROADCAST_PORT = 8086

    fun getInstalledVersion(context: Context): Pair<Int, String> {
        return try {
            val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pInfo.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION") pInfo.versionCode
            }
            val name = pInfo.versionName ?: "v$code"
            code to name
        } catch (_: Exception) {
            0 to "Unknown"
        }
    }

    data class UpdateInfo(
        val versionCode: Int,
        val versionName: String,
        val apkUrl: String,
        val changeLog: String,
        val serverIp: String
    )

    sealed class CheckResult {
        data class UpdateAvailable(val info: UpdateInfo, val isNewer: Boolean, val currentVersion: String) : CheckResult()
        data class UpToDate(val info: UpdateInfo, val currentVersion: String) : CheckResult()
        data class ServerReachedNoUpdateFile(val httpCode: Int, val serverIp: String, val message: String) : CheckResult()
        data class ServerUnreachable(val serverIp: String, val reason: String) : CheckResult()
        data class NetworkError(val reason: String) : CheckResult()
    }

    /**
     * Resolves the phone's current Wi-Fi IPv4 address.
     */
    fun getDeviceWifiIp(context: Context): String? {
        try {
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            if (wifiManager != null) {
                @Suppress("DEPRECATION")
                val ipInt = wifiManager.connectionInfo?.ipAddress ?: 0
                if (ipInt != 0) {
                    @Suppress("DEPRECATION")
                    val ip = Formatter.formatIpAddress(ipInt)
                    if (ip != "0.0.0.0" && !ip.startsWith("127.")) {
                        return ip
                    }
                }
            }

            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            for (intf in interfaces) {
                val name = intf.name.lowercase()
                if (!name.contains("wlan") && !name.contains("wifi") && !name.contains("ap")) continue
                val addrs = intf.inetAddresses ?: continue
                for (addr in addrs) {
                    if (!addr.isLoopbackAddress && addr is Inet4Address) {
                        return addr.hostAddress
                    }
                }
            }

            // Fallback: any active non-loopback IPv4
            for (intf in NetworkInterface.getNetworkInterfaces()) {
                val addrs = intf.inetAddresses ?: continue
                for (addr in addrs) {
                    if (!addr.isLoopbackAddress && addr is Inet4Address) {
                        return addr.hostAddress
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error resolving Wi-Fi IP", e)
        }
        return null
    }

    /**
     * Listens for the laptop's UDP discovery beacon. If found, returns the exact laptop server IP.
     */
    suspend fun discoverServerViaBeacon(timeoutMs: Int = 2000): String? = withContext(Dispatchers.IO) {
        var socket: DatagramSocket? = null
        try {
            socket = DatagramSocket(UDP_BROADCAST_PORT).apply {
                broadcast = true
                soTimeout = timeoutMs
            }
            val buf = ByteArray(1024)
            val packet = DatagramPacket(buf, buf.size)
            socket.receive(packet)
            val text = String(packet.data, 0, packet.length, Charsets.UTF_8)
            val json = JSONObject(text)
            if (json.optString("magic") == "NOTIFYLOG_UPDATE_BEACON") {
                val serverIp = json.optString("ip").trim()
                if (serverIp.isNotBlank()) {
                    return@withContext serverIp
                }
            }
        } catch (_: Exception) {
        } finally {
            socket?.close()
        }
        return@withContext null
    }

    /**
     * Auto-detects the laptop server IP by trying:
     * 1) UDP Broadcast Beacon
     * 2) Probing the laptop's known gateway / subnet addresses derived from the phone's Wi-Fi IP
     */
    suspend fun autoDetectServerIp(context: Context): String? = withContext(Dispatchers.IO) {
        // 1. Listen for beacon
        val beaconIp = discoverServerViaBeacon(timeoutMs = 1800)
        if (beaconIp != null) {
            return@withContext beaconIp
        }

        // 2. Derive subnet from phone IP (e.g. phone is 192.168.0.x -> check 192.168.0.102, .1, etc.)
        val phoneIp = getDeviceWifiIp(context)
        val candidates = mutableListOf<String>()

        // Common laptop addresses or current config
        candidates.add("192.168.0.102")

        if (!phoneIp.isNullOrBlank()) {
            val parts = phoneIp.split(".")
            if (parts.size == 4) {
                val prefix = "${parts[0]}.${parts[1]}.${parts[2]}"
                if (!candidates.contains("$prefix.102")) candidates.add("$prefix.102")
                if (!candidates.contains("$prefix.1")) candidates.add("$prefix.1") // router/hotspot laptop
            }
        }

        for (candidate in candidates) {
            if (pingServer(candidate)) {
                return@withContext candidate
            }
        }
        return@withContext null
    }

    suspend fun pingServer(ip: String): Boolean = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val url = URL("http://$ip:$DEFAULT_HTTP_PORT/ping")
            connection = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 1200
                readTimeout = 1200
                requestMethod = "GET"
            }
            return@withContext connection.responseCode == HttpURLConnection.HTTP_OK
        } catch (_: Exception) {
            return@withContext false
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * Accurately classifies server reachability vs missing update file vs available update vs up-to-date.
     */
    suspend fun checkUpdateDetailed(context: Context, serverIp: String): CheckResult = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        val fullUrl = "http://$serverIp:$DEFAULT_HTTP_PORT/update.json"
        try {
            val url = URL(fullUrl)
            connection = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 3500
                readTimeout = 3500
                requestMethod = "GET"
                useCaches = false
            }

            val code = connection.responseCode
            if (code == HttpURLConnection.HTTP_OK) {
                val jsonText = connection.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(jsonText)
                val targetCode = json.optInt("versionCode", 0)
                val targetName = json.optString("versionName", "")
                val rawApkUrl = json.optString("apkUrl", "")
                val changeLog = json.optString("changeLog", "")

                val effectiveApkUrl = if (rawApkUrl.startsWith("http")) {
                    rawApkUrl
                } else {
                    "http://$serverIp:$DEFAULT_HTTP_PORT/${rawApkUrl.removePrefix("/")}"
                }

                val currentAppCode = try {
                    val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pInfo.longVersionCode.toInt() else @Suppress("DEPRECATION") pInfo.versionCode
                } catch (_: Exception) {
                    0
                }
                val currentVersionName = try {
                    context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "v$currentAppCode"
                } catch (_: Exception) {
                    "Unknown"
                }

                val info = UpdateInfo(
                    versionCode = targetCode,
                    versionName = targetName,
                    apkUrl = effectiveApkUrl,
                    changeLog = changeLog,
                    serverIp = serverIp
                )

                return@withContext if (targetCode > currentAppCode) {
                    CheckResult.UpdateAvailable(info = info, isNewer = true, currentVersion = currentVersionName)
                } else {
                    CheckResult.UpToDate(info = info, currentVersion = currentVersionName)
                }
            } else if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                return@withContext CheckResult.ServerReachedNoUpdateFile(
                    httpCode = code,
                    serverIp = serverIp,
                    message = "Server is running at $serverIp:$DEFAULT_HTTP_PORT, but 'update.json' was not found (HTTP 404). Run server.py or rebuild."
                )
            } else {
                return@withContext CheckResult.ServerReachedNoUpdateFile(
                    httpCode = code,
                    serverIp = serverIp,
                    message = "Server responded with HTTP $code from http://$serverIp:$DEFAULT_HTTP_PORT/update.json."
                )
            }
        } catch (e: SocketTimeoutException) {
            return@withContext CheckResult.ServerUnreachable(
                serverIp = serverIp,
                reason = "Connection timed out connecting to $serverIp:$DEFAULT_HTTP_PORT. Check that phone and laptop are on the same Wi-Fi and port $DEFAULT_HTTP_PORT is allowed."
            )
        } catch (e: UnknownHostException) {
            return@withContext CheckResult.NetworkError("Unknown host '$serverIp'. Verify IP address format.")
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: e.message ?: "Connection refused"
            return@withContext CheckResult.ServerUnreachable(
                serverIp = serverIp,
                reason = "Could not reach server at $serverIp:$DEFAULT_HTTP_PORT ($msg)."
            )
        } finally {
            connection?.disconnect()
        }
    }

    suspend fun downloadApk(
        context: Context,
        apkUrl: String,
        onProgress: (Float) -> Unit = {}
    ): File? = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val url = URL(apkUrl)
            connection = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 40000
                requestMethod = "GET"
            }
            if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                val contentLength = connection.contentLength
                val dir = File(context.cacheDir, "updates").apply { mkdirs() }
                val destFile = File(dir, "NotifyLog_update.apk")
                if (destFile.exists()) destFile.delete()

                connection.inputStream.use { input ->
                    FileOutputStream(destFile).use { output ->
                        val buffer = ByteArray(8192)
                        var bytesRead: Int
                        var totalRead = 0L
                        while (input.read(buffer).also { bytesRead = it } != -1) {
                            output.write(buffer, 0, bytesRead)
                            totalRead += bytesRead
                            if (contentLength > 0) {
                                onProgress(totalRead.toFloat() / contentLength.toFloat())
                            }
                        }
                    }
                }
                return@withContext if (destFile.exists() && destFile.length() > 0) destFile else null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Download error", e)
        } finally {
            connection?.disconnect()
        }
        return@withContext null
    }

    fun installApk(context: Context, apkFile: File) {
        try {
            val uri: Uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
            } else {
                Uri.fromFile(apkFile)
            }
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(context, "Install error: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}
