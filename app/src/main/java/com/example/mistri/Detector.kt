package com.example.mistri

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

/** What one window of vibration looks like. [spectrum] is power per FFT bin. */
class Analysis(
    val rms: Float,
    val peakHz: Float,
    val spectrum: FloatArray,
    val hzPerBin: Float,
    val features: FloatArray,
)

private val BAND_EDGES_HZ = floatArrayOf(3f, 8f, 13f, 18f, 25f, 35f, 50f, 70f, 100f)

/** Analyses one window of 3-axis acceleration. Array length must be a power of two. */
fun analyze(x: FloatArray, y: FloatArray, z: FloatArray, sampleRate: Float): Analysis {
    val n = x.size
    val power = FloatArray(n / 2)
    var variance = 0.0
    for (axis in arrayOf(x, y, z)) {
        val mean = axis.average() // removes gravity
        val re = DoubleArray(n)
        val im = DoubleArray(n)
        for (i in 0 until n) {
            val v = axis[i] - mean
            variance += v * v / n
            re[i] = v * (0.5 - 0.5 * cos(2 * PI * i / (n - 1))) // Hann window
        }
        fft(re, im)
        for (k in power.indices) {
            power[k] += ((re[k] * re[k] + im[k] * im[k]) / (n.toDouble() * n)).toFloat()
        }
    }
    val hzPerBin = sampleRate / n
    var peak = -1
    for (k in power.indices) {
        if (k * hzPerBin >= 3f && (peak < 0 || power[k] > power[peak])) peak = k
    }
    val rms = sqrt(variance).toFloat()
    val features = FloatArray(BAND_EDGES_HZ.size) { b ->
        if (b == BAND_EDGES_HZ.size - 1) {
            log10(rms + 1e-4f) * 2 // overall level
        } else {
            var energy = 0f
            for (k in power.indices) {
                val f = k * hzPerBin
                if (f >= BAND_EDGES_HZ[b] && f < BAND_EDGES_HZ[b + 1]) energy += power[k]
            }
            log10(energy + 1e-5f)
        }
    }
    return Analysis(rms, maxOf(peak, 0) * hzPerBin, power, hzPerBin, features)
}

private fun fft(re: DoubleArray, im: DoubleArray) {
    val n = re.size
    var j = 0
    for (i in 1 until n) {
        var bit = n shr 1
        while (j and bit != 0) {
            j = j xor bit
            bit = bit shr 1
        }
        j = j xor bit
        if (i < j) {
            re[i] = re[j].also { re[j] = re[i] }
            im[i] = im[j].also { im[j] = im[i] }
        }
    }
    var len = 2
    while (len <= n) {
        val ang = -2 * PI / len
        for (start in 0 until n step len) {
            for (k in 0 until len / 2) {
                val wr = cos(ang * k)
                val wi = sin(ang * k)
                val a = start + k
                val b = a + len / 2
                val tr = re[b] * wr - im[b] * wi
                val ti = re[b] * wi + im[b] * wr
                re[b] = re[a] - tr
                im[b] = im[a] - ti
                re[a] += tr
                im[a] += ti
            }
        }
        len = len shl 1
    }
}

enum class Status { NO_BASELINE, LEARNING, NORMAL, CHECKING, ALERT, STOPPED }

/** Learns a machine's healthy vibration, then flags sustained departures from it. */
class Detector(
    private val threshold: Float = 4f,
    private val windowsToFlip: Int = 3,
    private val minWindows: Int = 6,
) {
    var status = Status.NO_BASELINE
        private set
    var score = 0f
        private set
    var baseline: Analysis? = null
        private set

    private val samples = mutableListOf<Analysis>()
    private var mean = FloatArray(0)
    private var spread = FloatArray(0)
    private var baselineRms = 0f
    private var bad = 0
    private var good = 0

    fun startLearning() {
        samples.clear()
        baseline = null
        score = 0f
        status = Status.LEARNING
    }

    /** Returns false if there was not enough data to learn from. */
    fun finishLearning(): Boolean {
        if (samples.size < minWindows) {
            status = Status.NO_BASELINE
            return false
        }
        val size = samples[0].features.size
        mean = FloatArray(size) { i -> samples.map { it.features[i] }.average().toFloat() }
        spread = FloatArray(size) { i ->
            val v = samples.map { (it.features[i] - mean[i]).let { d -> d * d } }.average()
            maxOf(sqrt(v).toFloat(), 0.15f)
        }
        baselineRms = samples.map { it.rms }.average().toFloat()
        val bins = samples[0].spectrum.size
        baseline = Analysis(
            baselineRms,
            samples.map { it.peakHz }.average().toFloat(),
            FloatArray(bins) { k -> samples.map { it.spectrum[k] }.average().toFloat() },
            samples[0].hzPerBin,
            mean,
        )
        bad = 0
        good = 0
        status = Status.NORMAL
        return true
    }

    fun add(a: Analysis): Status {
        when (status) {
            Status.NO_BASELINE -> return status
            Status.LEARNING -> {
                samples += a
                return status
            }
            else -> Unit
        }
        if (a.rms < baselineRms * 0.25f) {
            bad = 0
            good = 0
            score = 0f
            status = Status.STOPPED
            return status
        }
        score = a.features.indices.maxOf { abs(a.features[it] - mean[it]) / spread[it] }
        if (score > threshold) {
            bad++
            good = 0
            status = if (status == Status.ALERT || bad >= windowsToFlip) Status.ALERT else Status.CHECKING
        } else {
            good++
            bad = 0
            status = if (status == Status.ALERT && good < windowsToFlip) Status.ALERT else Status.NORMAL
        }
        return status
    }
}
