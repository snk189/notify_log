package com.example.notifylog.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import android.text.format.Formatter
import android.util.Log
import android.widget.Toast
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

object AppUpdateManager {

    private const val TAG = "AppUpdateManager"
    const val DEFAULT_HTTP_PORT = 8085
    const val UDP_BROADCAST_PORT = 8086
    private const val EXPECTED_SERVER_NAME = "NotifyLog-UpdateServer"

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

    fun getDeviceWifiIp(context: Context): String? {
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            if (interfaces != null) {
                for (intf in interfaces) {
                    if (!intf.isUp || intf.isLoopback) continue
                    val addrs = intf.inetAddresses ?: continue
                    for (addr in addrs) {
                        if (!addr.isLoopbackAddress && addr is Inet4Address) {
                            val host = addr.hostAddress ?: continue
                            if (host.startsWith("192.168.") || host.startsWith("10.") || host.startsWith("172.")) {
                                return host
                            }
                        }
                    }
                }
            }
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
        } catch (e: Exception) {
            Log.e(TAG, "Error resolving Wi-Fi IP", e)
        }
        return null
    }

    suspend fun discoverServerViaBeacon(timeoutMs: Int = 1800): String? = withContext(Dispatchers.IO) {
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
                if (serverIp.isNotBlank()) return@withContext serverIp
            }
        } catch (_: Exception) {
        } finally {
            socket?.close()
        }
        return@withContext null
    }

    /**
     * Scans all 254 hosts in parallel on the phone's Wi-Fi subnet (just like Dynamic Island's WifiOtaUpdater),
     * matching only a server that serves NotifyLog's update.json manifest.
     */
    suspend fun scanSubnetForServer(context: Context): String? = coroutineScope {
        val phoneIp = getDeviceWifiIp(context) ?: return@coroutineScope null
        val prefix = phoneIp.substringBeforeLast('.', "")
        if (prefix.isBlank()) return@coroutineScope null

        val jobs = (1..254).map { host ->
            async(Dispatchers.IO) {
                val ip = "$prefix.$host"
                if (ip == phoneIp) return@async null
                if (fetchValidUpdateJson(ip, 500) != null) ip else null
            }
        }
        jobs.awaitAll().firstOrNull { it != null }
    }

    suspend fun autoDetectServerIp(context: Context): String? = withContext(Dispatchers.IO) {
        // 1. Try fast subnet scan on update.json (verifies EXPECTED_SERVER_NAME)
        val scannedIp = scanSubnetForServer(context)
        if (scannedIp != null) return@withContext scannedIp

        // 2. Fallback to UDP beacon
        val beaconIp = discoverServerViaBeacon(timeoutMs = 1500)
        if (beaconIp != null && fetchValidUpdateJson(beaconIp, 1200) != null) {
            return@withContext beaconIp
        }
        return@withContext null
    }

    private fun fetchValidUpdateJson(ip: String, timeoutMs: Int): JSONObject? {
        if (ip.isBlank()) return null
        var conn: HttpURLConnection? = null
        return try {
            val url = URL("http://$ip:$DEFAULT_HTTP_PORT/update.json")
            conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                requestMethod = "GET"
                useCaches = false
            }
            if (conn.responseCode == HttpURLConnection.HTTP_OK) {
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                if (json.optString("serverName") == EXPECTED_SERVER_NAME || json.has("versionCode")) {
                    json
                } else {
                    null
                }
            } else {
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun checkUpdateDetailed(context: Context, serverIp: String): CheckResult = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        val cleanIp = serverIp.trim()
        val fullUrl = "http://$cleanIp:$DEFAULT_HTTP_PORT/update.json"
        try {
            val url = URL(fullUrl)
            connection = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 3000
                readTimeout = 3000
                requestMethod = "GET"
                useCaches = false
            }

            val code = connection.responseCode
            if (code == HttpURLConnection.HTTP_OK) {
                val jsonText = connection.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(jsonText)
                val targetCode = json.optInt("versionCode", 0)
                val targetName = json.optString("versionName", "")
                val changeLog = json.optString("changeLog", "")
                // Always pull APK from the reachable resolved IP directly
                val effectiveApkUrl = "http://$cleanIp:$DEFAULT_HTTP_PORT/NotifyLog.apk"

                val (currentAppCode, currentVersionName) = getInstalledVersion(context)
                val info = UpdateInfo(
                    versionCode = targetCode,
                    versionName = targetName,
                    apkUrl = effectiveApkUrl,
                    changeLog = changeLog,
                    serverIp = cleanIp
                )

                return@withContext if (targetCode > currentAppCode) {
                    CheckResult.UpdateAvailable(info = info, isNewer = true, currentVersion = currentVersionName)
                } else {
                    CheckResult.UpToDate(info = info, currentVersion = currentVersionName)
                }
            } else if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                return@withContext CheckResult.ServerReachedNoUpdateFile(
                    httpCode = code,
                    serverIp = cleanIp,
                    message = "Server is running at $cleanIp:$DEFAULT_HTTP_PORT, but 'update.json' was not found (HTTP 404)."
                )
            } else {
                return@withContext CheckResult.ServerReachedNoUpdateFile(
                    httpCode = code,
                    serverIp = cleanIp,
                    message = "Server responded with HTTP $code from http://$cleanIp:$DEFAULT_HTTP_PORT/update.json."
                )
            }
        } catch (e: SocketTimeoutException) {
            return@withContext CheckResult.ServerUnreachable(
                serverIp = cleanIp,
                reason = "Connection timed out to $cleanIp:$DEFAULT_HTTP_PORT. Ensure phone & laptop are on the same Wi-Fi."
            )
        } catch (e: UnknownHostException) {
            return@withContext CheckResult.NetworkError("Unknown host '$cleanIp'. Verify IP address format.")
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: e.message ?: "Connection refused"
            return@withContext CheckResult.ServerUnreachable(
                serverIp = cleanIp,
                reason = "Could not reach server at $cleanIp:$DEFAULT_HTTP_PORT ($msg)."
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
                val contentLength = connection.contentLengthLong.coerceAtLeast(1L)
                val dir = File(context.cacheDir, "updates").apply { mkdirs() }
                val destFile = File(dir, "NotifyLog_update.apk")
                if (destFile.exists()) destFile.delete()

                connection.inputStream.use { input ->
                    FileOutputStream(destFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var bytesRead: Int
                        var totalRead = 0L
                        while (input.read(buffer).also { bytesRead = it } != -1) {
                            output.write(buffer, 0, bytesRead)
                            totalRead += bytesRead
                            onProgress((totalRead.toFloat() / contentLength.toFloat()).coerceIn(0f, 1f))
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
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                !context.packageManager.canRequestPackageInstalls()
            ) {
                Toast.makeText(
                    context,
                    "Allow 'Install unknown apps' for NotifyLog, then tap Pull & Install Update again.",
                    Toast.LENGTH_LONG
                ).show()
                val permIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(permIntent)
                return
            }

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
