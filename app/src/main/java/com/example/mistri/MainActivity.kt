package com.example.mistri

import android.content.pm.ActivityInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.os.CountDownTimer
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mistri.ui.theme.MistriTheme
import kotlin.math.log10

private const val WINDOW = 512
private const val LEARN_SECONDS = 30

class MainActivity : ComponentActivity(), SensorEventListener {
    private lateinit var sensors: SensorManager
    private var accelerometer: Sensor? = null
    private var tone: ToneGenerator? = null
    private var timer: CountDownTimer? = null

    private val detector = Detector()
    private val x = FloatArray(WINDOW)
    private val y = FloatArray(WINDOW)
    private val z = FloatArray(WINDOW)
    private val t = LongArray(WINDOW)
    private var filled = 0

    private var status by mutableStateOf(Status.NO_BASELINE)
    private var live by mutableStateOf<Analysis?>(null)
    private var baseline by mutableStateOf<Analysis?>(null)
    private var score by mutableStateOf(0f)
    private var sampleRate by mutableStateOf(0f)
    private var secondsLeft by mutableIntStateOf(0)
    private var note by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        sensors = getSystemService(SENSOR_SERVICE) as SensorManager
        accelerometer = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (accelerometer == null) note = "This phone has no accelerometer."
        tone = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 100) }.getOrNull()
        enableEdgeToEdge()
        setContent {
            MistriTheme {
                MistriScreen(
                    status, live, baseline, score, sampleRate, secondsLeft, note,
                    onLearn = ::startLearning,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        filled = 0
        accelerometer?.let { sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_FASTEST) }
    }

    override fun onPause() {
        super.onPause()
        sensors.unregisterListener(this)
    }

    override fun onDestroy() {
        timer?.cancel()
        tone?.release()
        super.onDestroy()
    }

    private fun startLearning() {
        timer?.cancel()
        detector.startLearning()
        status = detector.status
        baseline = null
        note = ""
        filled = 0
        secondsLeft = LEARN_SECONDS
        timer = object : CountDownTimer(LEARN_SECONDS * 1000L, 1000L) {
            override fun onTick(ms: Long) {
                secondsLeft = ((ms + 999) / 1000).toInt()
            }

            override fun onFinish() {
                secondsLeft = 0
                if (!detector.finishLearning()) note = "Not enough data. Try again."
                status = detector.status
                baseline = detector.baseline
            }
        }.start()
    }

    override fun onSensorChanged(event: SensorEvent) {
        x[filled] = event.values[0]
        y[filled] = event.values[1]
        z[filled] = event.values[2]
        t[filled] = event.timestamp
        if (++filled < WINDOW) return

        val seconds = (t[WINDOW - 1] - t[0]) / 1e9f
        if (seconds > 0f) {
            sampleRate = (WINDOW - 1) / seconds
            val analysis = analyze(x, y, z, sampleRate)
            val before = status
            live = analysis
            status = detector.add(analysis)
            score = detector.score
            if (status == Status.ALERT && before != Status.ALERT) {
                tone?.startTone(ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK, 1500)
            }
        }
        // Keep the second half so consecutive windows overlap by 50%.
        val half = WINDOW / 2
        x.copyInto(x, 0, half)
        y.copyInto(y, 0, half)
        z.copyInto(z, 0, half)
        t.copyInto(t, 0, half)
        filled = half
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}

@Composable
private fun MistriScreen(
    status: Status,
    live: Analysis?,
    baseline: Analysis?,
    score: Float,
    sampleRate: Float,
    secondsLeft: Int,
    note: String,
    onLearn: () -> Unit,
) {
    val (color, title, message) = when (status) {
        Status.NO_BASELINE -> Triple(Color(0xFF374151), "Ready", "Place me on your machine, start it, then tap Learn.")
        Status.LEARNING -> Triple(Color(0xFF1D4ED8), "Learning  ${secondsLeft}s", "Keep the machine running normally. Don't touch the phone.")
        Status.NORMAL -> Triple(Color(0xFF15803D), "All good", "Your machine feels normal.")
        Status.CHECKING -> Triple(Color(0xFFB45309), "Checking...", "Something feels different. Let me make sure.")
        Status.ALERT -> Triple(Color(0xFFB91C1C), "Problem found", "Your machine is not running like it usually does. Switch it off and check it.")
        Status.STOPPED -> Triple(Color(0xFF374151), "Machine stopped", "I'll keep watching when it starts again.")
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B0F14))
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Mistri", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(color, RoundedCornerShape(24.dp))
                .padding(horizontal = 20.dp, vertical = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(message, color = Color.White, fontSize = 17.sp, textAlign = TextAlign.Center)
        }
        if (note.isNotEmpty()) Text(note, color = Color(0xFFFCA5A5))

        Text("Live vibration (yellow) vs healthy (green), 0-100 Hz", color = Color(0xFF9CA3AF), fontSize = 13.sp)
        Spectrum(live, baseline)

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Stat("Strength", live?.let { "%.3f".format(it.rms) } ?: "-")
            Stat("Peak", live?.let { "%.0f Hz".format(it.peakHz) } ?: "-")
            Stat("Change", if (baseline != null) "%.1f".format(score) else "-")
            Stat("Sensor", if (sampleRate > 0) "%.0f Hz".format(sampleRate) else "-")
        }

        Button(
            onClick = onLearn,
            enabled = status != Status.LEARNING,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEAB308), contentColor = Color.Black),
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp),
        ) {
            Text(if (baseline == null) "Learn my machine" else "Learn again", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
        Text(label, color = Color(0xFF9CA3AF), fontSize = 12.sp)
    }
}

@Composable
private fun Spectrum(live: Analysis?, baseline: Analysis?) {
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(220.dp)
            .background(Color(0xFF111827), RoundedCornerShape(16.dp))
            .padding(10.dp)
    ) {
        for (i in 1..3) {
            val gx = size.width * i / 4
            drawLine(Color(0xFF1F2937), Offset(gx, 0f), Offset(gx, size.height))
        }
        fun trace(a: Analysis?, color: Color) {
            if (a == null) return
            val path = Path()
            var first = true
            for (k in a.spectrum.indices) {
                val hz = k * a.hzPerBin
                if (hz > 100f) break
                // Log scale from 1e-6 to 10 so small and large vibrations both show.
                val level = ((log10(a.spectrum[k] + 1e-6f) + 6f) / 7f).coerceIn(0f, 1f)
                val px = size.width * hz / 100f
                val py = size.height * (1f - level)
                if (first) path.moveTo(px, py) else path.lineTo(px, py)
                first = false
            }
            drawPath(path, color, style = Stroke(width = 2.dp.toPx()))
        }
        trace(baseline, Color(0xFF22C55E))
        trace(live, Color(0xFFEAB308))
    }
}
