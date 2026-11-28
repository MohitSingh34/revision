package com.example.revision.debug

import android.content.Context
import android.os.Build
import android.os.Process
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.URL
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

object LanLogStreamer {
    private const val TAG = "LanLogStreamer"
    private const val HTTP_PORT = 9876
    private const val UDP_PORT = 9877
    private const val DISCOVER_MSG = "REVISION_LOG_DISCOVER"
    private const val REPLY_PREFIX = "REVISION_LOG_HERE:"

    private val started = AtomicBoolean(false)
    private val logQueue = LinkedBlockingQueue<String>(2000)
    @Volatile private var targetBaseUrl: String? = null

    fun start(context: Context) {
        if (!started.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        val crashFile = File(appContext.filesDir, "pending_crash.log")
        val deviceLabel = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
        val pid = Process.myPid()

        installCrashHandler(crashFile, deviceLabel)

        // Thread 1: Discovery + periodic batch sender (flushes every ~300ms even if logcat is quiet)
        Thread({
            while (true) {
                if (targetBaseUrl == null) {
                    targetBaseUrl = discoverReceiver()
                }
                val base = targetBaseUrl
                if (base != null) {
                    shipPendingCrash(base, deviceLabel, crashFile)
                    sendBatch(base, deviceLabel, "info", listOf("LanLogStreamer connected (pid=$pid)"))
                    Log.i(TAG, "Logcat stream active for pid=$pid")
                    break
                }
                Thread.sleep(2500)
            }

            val batch = mutableListOf<String>()
            while (true) {
                val first = logQueue.poll(300, TimeUnit.MILLISECONDS)
                if (first != null) {
                    batch.add(first)
                    logQueue.drainTo(batch, 39)
                }
                if (batch.isNotEmpty()) {
                    val base = targetBaseUrl ?: discoverReceiver().also { targetBaseUrl = it }
                    if (base != null) {
                        val ok = sendBatch(base, deviceLabel, "logcat", batch.toList())
                        if (ok) {
                            batch.clear()
                        } else {
                            targetBaseUrl = null
                            Thread.sleep(1000)
                        }
                    } else if (batch.size > 400) {
                        batch.subList(0, batch.size - 200).clear()
                    }
                }
            }
        }, "LanLogSender").apply {
            isDaemon = true
            start()
        }

        // Thread 2: Stream this app's own logcat lines into logQueue
        Thread({
            streamLogcat(pid)
        }, "LanLogReader").apply {
            isDaemon = true
            start()
        }
    }

    private fun enqueue(line: String) {
        if (!logQueue.offer(line)) {
            logQueue.poll()
            logQueue.offer(line)
        }
    }

    private fun installCrashHandler(crashFile: File, deviceLabel: String) {
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val trace = buildString {
                    appendLine("UNCAUGHT EXCEPTION on thread ${thread.name}:")
                    appendLine(throwable.stackTraceToString())
                }
                crashFile.writeText(trace)
                targetBaseUrl?.let { base ->
                    sendBatch(base, deviceLabel, "crash", trace.lines())
                }
            } catch (_: Throwable) {
            }
            prev?.uncaughtException(thread, throwable)
        }
    }

    private fun shipPendingCrash(baseUrl: String, device: String, crashFile: File) {
        if (!crashFile.exists()) return
        val lines = runCatching { crashFile.readLines() }.getOrNull().orEmpty()
        if (lines.isNotEmpty() && sendBatch(baseUrl, device, "crash", lines)) {
            crashFile.delete()
        }
    }

    private fun streamLogcat(pid: Int) {
        val pidStr = pid.toString()
        var usePidFlag = true
        while (true) {
            val cmd = if (usePidFlag) {
                listOf("logcat", "--pid=$pid", "-v", "time")
            } else {
                listOf("logcat", "-v", "time")
            }
            try {
                val proc = ProcessBuilder(cmd).redirectErrorStream(true).start()
                var count = 0
                BufferedReader(InputStreamReader(proc.inputStream)).use { reader ->
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (usePidFlag || line.contains("($pidStr)") || line.contains(" $pidStr ")) {
                            enqueue(line)
                            count++
                        }
                    }
                }
                val code = proc.waitFor()
                enqueue("[LanLogReader] logcat exited (code=$code, lines=$count, cmd=$cmd)")
                if (usePidFlag && count == 0) {
                    usePidFlag = false
                }
            } catch (t: Throwable) {
                enqueue("[LanLogReader] logcat error: ${t.message}")
                usePidFlag = false
            }
            Thread.sleep(2000)
        }
    }

    private fun discoverReceiver(): String? {
        val broadcastTargets = mutableSetOf("255.255.255.255")
        runCatching {
            val ifaces = NetworkInterface.getNetworkInterfaces()
            while (ifaces.hasMoreElements()) {
                val iface = ifaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                for (ia in iface.interfaceAddresses) {
                    ia.broadcast?.hostAddress?.let { broadcastTargets.add(it) }
                }
            }
        }

        runCatching {
            DatagramSocket().use { sock ->
                sock.broadcast = true
                sock.soTimeout = 1200
                val data = DISCOVER_MSG.toByteArray(Charsets.UTF_8)
                for (host in broadcastTargets) {
                    runCatching {
                        val pkt = DatagramPacket(data, data.size, InetAddress.getByName(host), UDP_PORT)
                        sock.send(pkt)
                    }
                }
                val buf = ByteArray(256)
                val resp = DatagramPacket(buf, buf.size)
                sock.receive(resp)
                val msg = String(resp.data, 0, resp.length, Charsets.UTF_8)
                if (msg.startsWith(REPLY_PREFIX)) {
                    val port = msg.removePrefix(REPLY_PREFIX).trim().toIntOrNull() ?: HTTP_PORT
                    return "http://${resp.address.hostAddress}:$port"
                }
            }
        }

        for (gw in listOf("192.168.43.1", "192.168.49.1", "10.42.0.1", "192.168.137.1")) {
            if (checkHealth("http://$gw:$HTTP_PORT")) {
                return "http://$gw:$HTTP_PORT"
            }
        }
        return null
    }

    private fun checkHealth(baseUrl: String): Boolean {
        return runCatching {
            val conn = (URL("$baseUrl/health").openConnection() as HttpURLConnection).apply {
                connectTimeout = 500
                readTimeout = 500
                requestMethod = "GET"
            }
            conn.responseCode == 200
        }.getOrDefault(false)
    }

    private fun sendBatch(baseUrl: String, device: String, kind: String, lines: List<String>): Boolean {
        return runCatching {
            val payload = JSONObject().apply {
                put("device", device)
                put("kind", kind)
                put("lines", JSONArray(lines))
            }.toString().toByteArray(Charsets.UTF_8)

            val conn = (URL("$baseUrl/logs").openConnection() as HttpURLConnection).apply {
                connectTimeout = 1000
                readTimeout = 1500
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
            conn.outputStream.use { it.write(payload) }
            conn.responseCode in 200..299
        }.getOrDefault(false)
    }
}
