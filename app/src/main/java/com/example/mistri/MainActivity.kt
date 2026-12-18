package com.example.mistri

import android.content.ClipData
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import java.io.File
import kotlin.concurrent.thread
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.os.CountDownTimer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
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
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var lang by mutableStateOf(Lang.ENGLISH)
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

    private var diagnosis by mutableStateOf<Diagnosis?>(null)
    private var problem: Readings? = null
    private var cameraOpen = false
    private var request = 0
    private val photo by lazy { File(cacheDir, "machine.jpg") }
    private val photoUri: Uri by lazy { FileProvider.getUriForFile(this, "$packageName.files", photo) }
    private var asking by mutableStateOf(false)
    private var hasPhoto by mutableStateOf(false)
    private var photoVersion by mutableIntStateOf(0)
    private var question by mutableStateOf("")
    private val camera = registerForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        cameraOpen = false
        if (taken) photoReady()
    }
    private val gallery = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        cameraOpen = false
        if (uri != null) {
            runCatching {
                contentResolver.openInputStream(uri)!!.use { input -> photo.outputStream().use { input.copyTo(it) } }
            }.onSuccess { photoReady() }.onFailure { note = "Could not open that photo." }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        sensors = getSystemService(SENSOR_SERVICE) as SensorManager
        accelerometer = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (accelerometer == null) note = "This phone has no accelerometer."
        tone = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 100) }.getOrNull()
        tts = TextToSpeech(this) { result ->
            ttsReady = result == TextToSpeech.SUCCESS
            Log.i("MistriVoice", "init=$result engine=${tts?.defaultEngine}")
            runCatching {
                tts?.voices.orEmpty()
                    .filter { v -> Lang.entries.any { it.locale.language == v.locale.language } && v.locale.country == "IN" }
                    .forEach { Log.i("MistriVoice", "${it.name} network=${it.isNetworkConnectionRequired} features=${it.features}") }
            }
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {
                    Log.i("MistriVoice", "speaking $id")
                }

                override fun onDone(id: String?) {
                    Log.i("MistriVoice", "done $id")
                }

                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) = onError(id, TextToSpeech.ERROR)

                override fun onError(id: String?, errorCode: Int) {
                    Log.w("MistriVoice", "error $errorCode on $id")
                    runOnUiThread { note = "The ${lang.label} voice could not play (error $errorCode). It may need downloading." }
                }
            })
        }
        val prefs = getPreferences(MODE_PRIVATE)
        prefs.edit().remove("apiKey").apply() // earlier builds stored a key here
        lang = Lang.entries.firstOrNull { it.name == prefs.getString("lang", null) } ?: Lang.ENGLISH
        // Dark status-bar icons on the light screens, even when the phone is in dark mode.
        val bars = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        setContent {
            MistriTheme(darkTheme = false, dynamicColor = false) {
                val current = diagnosis
                if (current != null) {
                    BackHandler { closeDiagnosis() }
                    DiagnosisScreen(
                        current,
                        lang,
                        onSend = ::sendToMechanic,
                        onListen = ::speak,
                        onRetake = ::askAgain,
                        onClose = ::closeDiagnosis,
                    )
                } else if (asking) {
                    BackHandler { closeDiagnosis() }
                    AskScreen(
                        lang, photo, hasPhoto, photoVersion, question,
                        onQuestion = { question = it },
                        onCamera = ::openCamera,
                        onGallery = ::openGallery,
                        onRemovePhoto = { hasPhoto = false },
                        onAsk = ::diagnose,
                        onBack = ::closeDiagnosis,
                    )
                } else MistriScreen(
                    status, live, baseline, score, sampleRate, secondsLeft, LEARN_SECONDS, note,
                    onLearn = ::startLearning,
                    onShow = ::openAsk,
                    lang = lang,
                    onLang = {
                        lang = it
                        prefs.edit().putString("lang", it.name).apply()
                        say(Event.LEARNED)
                    },
                )
            }
        }
    }

    private fun openAsk() {
        tts?.stop()
        hasPhoto = false
        question = ""
        asking = true
    }

    private fun askAgain() {
        request++
        tts?.stop()
        diagnosis = null
    }

    private fun photoReady() {
        hasPhoto = true
        photoVersion++
    }

    private fun openGallery() {
        cameraOpen = true
        runCatching {
            gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }.onFailure {
            cameraOpen = false
            note = "Could not open the gallery."
        }
    }

    private fun openCamera() {
        tts?.stop()
        cameraOpen = true
        runCatching { camera.launch(photoUri) }.onFailure {
            cameraOpen = false
            note = "Could not open the camera."
        }
    }

    private fun diagnose() {
        val mine = ++request
        val language = lang
        val readings = problem
        val image = photo.takeIf { hasPhoto }
        val text = question
        diagnosis = Diagnosis.Working
        thread {
            val result = runCatching { askMistri(image, text, language, readings) }
            runOnUiThread {
                if (mine != request || diagnosis == null) return@runOnUiThread
                diagnosis = result.fold(
                    { Diagnosis.Ready(it) },
                    { Diagnosis.Failed(it.message ?: "Something went wrong. Try again.") },
                )
                result.onSuccess(::speak)
            }
        }
    }

    private fun closeDiagnosis() {
        request++
        tts?.stop()
        diagnosis = null
        asking = false
        filled = 0
    }

    private fun sendToMechanic(text: String) {
        val mine = question.trim().takeIf { it.isNotEmpty() }?.let { "What I noticed: $it\n\n" }.orEmpty()
        val send = Intent(Intent.ACTION_SEND).apply {
            putExtra(Intent.EXTRA_TEXT, "Mistri found a problem with my machine.\n\n$mine$text")
            if (hasPhoto) {
                type = "image/jpeg"
                putExtra(Intent.EXTRA_STREAM, photoUri)
                clipData = ClipData.newRawUri(null, photoUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } else {
                type = "text/plain"
            }
        }
        startActivity(Intent.createChooser(send, "Send to mechanic"))
    }

    private fun say(event: Event) = speak(spoken(lang, event))

    private fun speak(text: String) {
        val engine = tts
        if (engine == null || !ttsReady) {
            note = "Voice is not ready on this phone yet."
            return
        }
        if (engine.setLanguage(lang.locale) < TextToSpeech.LANG_AVAILABLE) {
            note = "This phone has no ${lang.label} voice. Install it in Settings > Text-to-speech."
            return
        }
        // Prefer a voice that is already on the phone, so it works in airplane mode.
        runCatching {
            engine.voices.orEmpty()
                .filter { it.locale.language == lang.locale.language }
                .filter { TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features }
                .sortedWith(compareBy({ it.isNetworkConnectionRequired }, { it.locale.country != "IN" }, { it.name }))
                .firstOrNull()
                ?.let { engine.voice = it }
        }
        Log.i("MistriVoice", "speaking in $lang with ${engine.voice?.name}")
        note = ""
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "mistri")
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
        tts?.shutdown()
        super.onDestroy()
    }

    private fun startLearning() {
        timer?.cancel()
        detector.startLearning()
        problem = null
        status = detector.status
        baseline = null
        note = ""
        filled = 0
        say(Event.LEARNING)
        secondsLeft = LEARN_SECONDS
        timer = object : CountDownTimer(LEARN_SECONDS * 1000L, 1000L) {
            override fun onTick(ms: Long) {
                secondsLeft = ((ms + 999) / 1000).toInt()
            }

            override fun onFinish() {
                secondsLeft = 0
                val learned = detector.finishLearning()
                say(if (learned) Event.LEARNED else Event.LEARN_FAILED)
                status = detector.status
                baseline = detector.baseline
            }
        }.start()
    }

    override fun onSensorChanged(event: SensorEvent) {
        // While taking a photo or reading the answer the phone is in someone's hand.
        if (cameraOpen || asking || diagnosis != null) {
            filled = 0
            return
        }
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
            val strength = analysis.rms / (detector.baseline?.rms ?: analysis.rms).coerceAtLeast(1e-6f)
            if (status == Status.ALERT && detector.score > (problem?.change ?: 0f)) {
                problem = Readings(strength, analysis.peakHz, detector.baseline?.peakHz ?: 0f, detector.score)
            }
            eventFor(before, status, strength)?.let { event ->
                if (status == Status.ALERT) tone?.startTone(ToneGenerator.TONE_PROP_BEEP2, 400)
                say(event)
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

