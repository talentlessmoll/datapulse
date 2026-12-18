package com.hexaro.datapulse.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL

object SpeedTestEngine {

    val servers = listOf(
        SpeedTestServer(
            id = "cf-global",
            name = "Cloudflare Edge",
            location = "Anycast (Nearest POP)",
            downloadUrl = "https://speed.cloudflare.com/__down?bytes=10000000",
            uploadUrl = "https://speed.cloudflare.com/__up"
        ),
        SpeedTestServer(
            id = "cf-light",
            name = "Cloudflare Light (4 MB)",
            location = "Anycast (Low-Data Mode)",
            downloadUrl = "https://speed.cloudflare.com/__down?bytes=4000000",
            uploadUrl = "https://speed.cloudflare.com/__up"
        )
    )

    suspend fun runSpeedTest(
        server: SpeedTestServer,
        onUpdate: (SpeedTestState) -> Unit
    ) = withContext(Dispatchers.IO) {
        try {
            onUpdate(SpeedTestState(phase = SpeedTestPhase.PINGING, progress = 0.08f))
            val pingUrl = server.downloadUrl.substringBefore("?")
            // Warm up DNS + TLS handshake once before measuring RTT
            runCatching { measureHttpPing(pingUrl) }
            val samples = (1..3).map { measureHttpPing(pingUrl) }
            val ping = samples.minOrNull() ?: samples.first()
            val jitter = if (samples.size > 1) {
                samples.zipWithNext { a, b -> kotlin.math.abs(a - b) }.average().toLong()
            } else {
                0L
            }

            val dlHistory = ArrayList<Double>()
            onUpdate(SpeedTestState(phase = SpeedTestPhase.DOWNLOADING, pingMs = ping, jitterMs = jitter, progress = 0.15f))
            val downMbps = measureDownload(server.downloadUrl) { progress, mbps ->
                dlHistory.add(mbps)
                onUpdate(
                    SpeedTestState(
                        phase = SpeedTestPhase.DOWNLOADING,
                        pingMs = ping,
                        jitterMs = jitter,
                        downloadMbps = mbps,
                        downloadHistory = dlHistory.toList(),
                        progress = 0.15f + progress * 0.45f
                    )
                )
            }

            val ulHistory = ArrayList<Double>()
            onUpdate(
                SpeedTestState(
                    phase = SpeedTestPhase.UPLOADING,
                    pingMs = ping,
                    jitterMs = jitter,
                    downloadMbps = downMbps,
                    downloadHistory = dlHistory.toList(),
                    progress = 0.62f
                )
            )
            val upMbps = measureUpload(server.uploadUrl) { progress, mbps ->
                ulHistory.add(mbps)
                onUpdate(
                    SpeedTestState(
                        phase = SpeedTestPhase.UPLOADING,
                        pingMs = ping,
                        jitterMs = jitter,
                        downloadMbps = downMbps,
                        uploadMbps = mbps,
                        downloadHistory = dlHistory.toList(),
                        uploadHistory = ulHistory.toList(),
                        progress = 0.62f + progress * 0.35f
                    )
                )
            }

            onUpdate(
                SpeedTestState(
                    phase = SpeedTestPhase.DONE,
                    pingMs = ping,
                    jitterMs = jitter,
                    downloadMbps = downMbps,
                    uploadMbps = upMbps,
                    downloadHistory = dlHistory.toList(),
                    uploadHistory = ulHistory.toList(),
                    progress = 1f
                )
            )
        } catch (e: Exception) {
            onUpdate(
                SpeedTestState(
                    phase = SpeedTestPhase.ERROR,
                    errorMessage = e.message ?: "Speed test failed"
                )
            )
        }
    }

    suspend fun runDiagnostics(connectionType: String): DiagnosticEntry = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val dnsOk = runCatching { InetAddress.getByName("one.one.one.one") != null }.getOrDefault(false)
        var httpOk = false
        var latencyMs: Long? = null
        var downMbps: Double? = null

        if (dnsOk) {
            latencyMs = runCatching { measureHttpPing("https://cp.cloudflare.com/generate_204") }.getOrNull()
            httpOk = latencyMs != null
            if (httpOk) {
                downMbps = runCatching {
                    measureDownload("https://speed.cloudflare.com/__down?bytes=2000000") { _, _ -> }
                }.getOrNull()
            }
        }

        val summary = when {
            !dnsOk -> "DNS resolution failed"
            !httpOk -> "DNS OK, HTTP reachability failed"
            else -> "Healthy (${latencyMs} ms ping, ${"%.2f".format(downMbps ?: 0.0)} Mbps)"
        }

        DiagnosticEntry(
            timestampMs = now,
            connectionType = connectionType,
            dnsOk = dnsOk,
            httpOk = httpOk,
            latencyMs = latencyMs,
            downloadMbps = downMbps,
            summary = summary
        )
    }

    private fun measureHttpPing(baseUrl: String): Long {
        val conn = (URL(baseUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "HEAD"
            connectTimeout = 5000
            readTimeout = 5000
        }
        val t0 = System.nanoTime()
        conn.connect()
        conn.responseCode
        val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
        conn.disconnect()
        return elapsedMs.coerceAtLeast(1L)
    }

    private fun measureDownload(
        url: String,
        onProgress: (Float, Double) -> Unit
    ): Double {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 15000
        }
        val expected = conn.contentLengthLong.takeIf { it > 0 } ?: 10_000_000L
        val buffer = ByteArray(16 * 1024)
        var totalBytes = 0L
        val t0 = System.nanoTime()
        var lastEmit = t0

        val stream: InputStream = conn.inputStream
        stream.use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                totalBytes += read
                val now = System.nanoTime()
                if (now - lastEmit > 150_000_000L) {
                    val secs = ((now - t0) / 1_000_000_000.0).coerceAtLeast(0.05)
                    val mbps = (totalBytes * 8.0) / (secs * 1_000_000.0)
                    onProgress((totalBytes.toFloat() / expected.toFloat()).coerceIn(0f, 1f), mbps)
                    lastEmit = now
                }
            }
        }
        conn.disconnect()
        val totalSecs = ((System.nanoTime() - t0) / 1_000_000_000.0).coerceAtLeast(0.05)
        return (totalBytes * 8.0) / (totalSecs * 1_000_000.0)
    }

    private fun measureUpload(
        url: String,
        onProgress: (Float, Double) -> Unit
    ): Double {
        val totalSize = 2_000_000
        val chunk = ByteArray(16 * 1024) { 0x5A }
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            setFixedLengthStreamingMode(totalSize)
            setRequestProperty("Content-Type", "application/octet-stream")
            connectTimeout = 8000
            readTimeout = 15000
        }

        var sent = 0
        val t0 = System.nanoTime()
        var lastEmit = t0
        conn.outputStream.use { out ->
            while (sent < totalSize) {
                val toWrite = minOf(chunk.size, totalSize - sent)
                out.write(chunk, 0, toWrite)
                sent += toWrite
                val now = System.nanoTime()
                if (now - lastEmit > 150_000_000L) {
                    val secs = ((now - t0) / 1_000_000_000.0).coerceAtLeast(0.05)
                    val mbps = (sent * 8.0) / (secs * 1_000_000.0)
                    onProgress((sent.toFloat() / totalSize.toFloat()).coerceIn(0f, 1f), mbps)
                    lastEmit = now
                }
            }
            out.flush()
        }
        conn.responseCode
        conn.disconnect()
        val totalSecs = ((System.nanoTime() - t0) / 1_000_000_000.0).coerceAtLeast(0.05)
        return (sent * 8.0) / (totalSecs * 1_000_000.0)
    }
}
