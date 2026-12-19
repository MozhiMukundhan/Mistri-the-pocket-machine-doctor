package com.example.mistri

import android.Manifest
import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import android.os.SystemClock
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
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
import android.widget.Toast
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
private const val SMS_SENT = "com.example.mistri.SMS_SENT"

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

    private val alerts = OwnerAlerts()
    private var owner by mutableStateOf("")
    private var ownerOpen by mutableStateOf(false)
    private var smsNote by mutableStateOf("")
    private var exiting by mutableStateOf(false)
    private var pendingOwner: String? = null
    private var smsId = 0
    private var failedSms = -1
    private val smsPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val number = pendingOwner
        pendingOwner = null
        if (granted && number != null) storeOwner(number) else if (!granted) smsNote = ownerWords(lang).noPermission
    }
    private val smsResult = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = smsFinished(
            intent.getIntExtra("id", 0),
            Sms.entries[intent.getIntExtra("kind", 0)],
            resultCode == Activity.RESULT_OK,
        )
    }
    private val batteryChange = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            if (level < 0 || scale <= 0 || owner.isEmpty() || status == Status.NO_BASELINE) return
            val percent = level * 100 / scale
            val charging = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
            if (alerts.battery(percent, charging)) sendSms(Sms.BATTERY, percent)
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
        owner = prefs.getString("owner", "").orEmpty()
        ContextCompat.registerReceiver(this, smsResult, IntentFilter(SMS_SENT), ContextCompat.RECEIVER_NOT_EXPORTED)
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
                        onFindMechanic = ::findMechanic,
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
                } else if (ownerOpen) {
                    BackHandler { closeOwner() }
                    OwnerScreen(
                        lang, owner, smsNote,
                        onSave = ::saveOwner,
                        onTest = { sendSms(Sms.TEST) },
                        onTurnOff = { storeOwner("") },
                        onBack = ::closeOwner,
                    )
                } else {
                    BackHandler { exiting = true }
                    MistriScreen(
                        status, live, baseline, score, sampleRate, secondsLeft, LEARN_SECONDS, note,
                        onLearn = ::startLearning,
                        onShow = ::openAsk,
                        lang = lang,
                        onLang = {
                            lang = it
                            prefs.edit().putString("lang", it.name).apply()
                            say(Event.LEARNED)
                        },
                        ownerNumber = owner,
                        smsNote = smsNote,
                        onOwner = {
                            smsNote = ""
                            ownerOpen = true
                        },
                    )
                    if (exiting) ExitDialog(
                        lang,
                        watching = status != Status.NO_BASELINE,
                        onStay = { exiting = false },
                        onExit = { finish() },
                    )
                }
            }
        }
    }

    private fun closeOwner() {
        ownerOpen = false
        smsNote = ""
        filled = 0
    }

    private fun smsAllowed() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED

    private fun saveOwner(raw: String) {
        val number = cleanNumber(raw)
        if (number == null) {
            smsNote = ownerWords(lang).badNumber
        } else if (smsAllowed()) {
            storeOwner(number)
        } else {
            pendingOwner = number
            smsPermission.launch(Manifest.permission.SEND_SMS)
        }
    }

    private fun storeOwner(number: String) {
        owner = number
        smsNote = ""
        getPreferences(MODE_PRIVATE).edit().putString("owner", number).apply()
    }

    private fun sendSms(kind: Sms, battery: Int = 0) {
        val id = ++smsId
        if (!smsAllowed()) {
            smsFinished(id, kind, false)
            smsNote = ownerWords(lang).noPermission
            return
        }
        smsNote = ownerWords(lang).sending
        runCatching {
            val sms = smsManager()
            val parts = sms.divideMessage(smsText(lang, kind, battery))
            val results = ArrayList(parts.indices.map { part ->
                PendingIntent.getBroadcast(
                    this, id * 10 + part,
                    Intent(SMS_SENT).setPackage(packageName).putExtra("id", id).putExtra("kind", kind.ordinal),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
            })
            sms.sendMultipartTextMessage(owner, null, parts, results, null)
        }.onFailure {
            Log.w("MistriSms", "could not send", it)
            smsFinished(id, kind, false)
        }
    }

    @Suppress("DEPRECATION")
    private fun smsManager(): SmsManager {
        val sim = SubscriptionManager.getDefaultSmsSubscriptionId()
        val chosen = sim != SubscriptionManager.INVALID_SUBSCRIPTION_ID
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = getSystemService(SmsManager::class.java)
            if (chosen) manager.createForSubscriptionId(sim) else manager
        } else if (chosen) SmsManager.getSmsManagerForSubscriptionId(sim) else SmsManager.getDefault()
    }

    /** A long SMS reports once per part, so one failed part means the whole message failed. */
    private fun smsFinished(id: Int, kind: Sms, ok: Boolean) {
        Log.i("MistriSms", "$kind sent=$ok")
        if (!ok && id != failedSms) {
            failedSms = id
            when (kind) {
                Sms.PROBLEM -> alerts.problemFailed(SystemClock.elapsedRealtime())
                Sms.BATTERY -> alerts.batteryFailed()
                Sms.TEST -> Unit
            }
        }
        if (id == smsId) smsNote = if (id == failedSms) ownerWords(lang).failed else ownerWords(lang).sent
    }

    /** Opens a map search. The owner picks the shop and calls; Mistri contacts nobody by itself. */
    private fun findMechanic() {
        val url = Uri.parse("https://www.google.com/maps/search/?api=1&query=" + Uri.encode("electric motor and pump repair near me"))
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, url)) }
            .onFailure { Toast.makeText(this, "Could not open a map or browser on this phone.", Toast.LENGTH_LONG).show() }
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
        ContextCompat.registerReceiver(
            this, batteryChange, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    override fun onPause() {
        super.onPause()
        sensors.unregisterListener(this)
        unregisterReceiver(batteryChange)
    }

    override fun onDestroy() {
        unregisterReceiver(smsResult)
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
        if (cameraOpen || asking || ownerOpen || diagnosis != null) {
            alerts.problem(false, 0)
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
            if (owner.isNotEmpty() && alerts.problem(status == Status.ALERT, SystemClock.elapsedRealtime())) sendSms(Sms.PROBLEM)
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

