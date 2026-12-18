package com.hexaro.datapulse.data

import android.net.TrafficStats
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class SpeedTracker {

    private val _samples = MutableStateFlow<List<SpeedSample>>(emptyList())
    val samples: StateFlow<List<SpeedSample>> = _samples.asStateFlow()

    private val _latest = MutableStateFlow(SpeedSample(0L, 0L, 0L))
    val latest: StateFlow<SpeedSample> = _latest.asStateFlow()

    private var job: Job? = null

    fun start(scope: CoroutineScope) {
        if (job?.isActive == true) return
        job = scope.launch(Dispatchers.Default) {
            var prevRx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
            var prevTx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
            var prevTime = System.currentTimeMillis()

            while (isActive) {
                delay(1000L)
                val now = System.currentTimeMillis()
                val curRx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
                val curTx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
                val elapsedMs = (now - prevTime).coerceAtLeast(1L)

                val rxPerSec = ((curRx - prevRx).coerceAtLeast(0L) * 1000L) / elapsedMs
                val txPerSec = ((curTx - prevTx).coerceAtLeast(0L) * 1000L) / elapsedMs

                prevRx = curRx
                prevTx = curTx
                prevTime = now

                val sample = SpeedSample(now, rxPerSec, txPerSec)
                _latest.value = sample
                _samples.value = (_samples.value + sample).takeLast(60)
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }
}
