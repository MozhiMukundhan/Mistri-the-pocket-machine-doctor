package com.example.mistri

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.log10

private val Background = Palette.Background
private val Surface = Palette.Card
private val Muted = Palette.Muted
private val Yellow = Palette.Yellow
private val Ink = Palette.Ink

/** All on-screen text, so the whole app follows the language buttons. */
class Words(
    val tagline: String,
    val status: (Status) -> Pair<String, String>,
    val steps: List<String>,
    val learn: String,
    val learnAgain: String,
    val show: String,
    val details: String,
    val hideDetails: String,
    val says: String,
    val looking: String,
    val send: String,
    val listen: String,
    val canBeWrong: String,
    val retake: String,
    val back: String,
    val findMechanic: String,
)

fun words(lang: Lang): Words = when (lang) {
    Lang.ENGLISH -> Words(
        tagline = "Your pocket machine doctor",
        status = {
            when (it) {
                Status.NO_BASELINE -> "Let's begin" to "Three easy steps"
                Status.LEARNING -> "Listening..." to "Keep the machine running. Don't touch the phone."
                Status.NORMAL -> "All good" to "Your machine feels normal"
                Status.CHECKING -> "One moment" to "Something feels different. Let me make sure."
                Status.ALERT -> "Problem found" to "Switch your machine off and check it"
                Status.STOPPED -> "Machine is off" to "I'll keep watching when it starts again"
            }
        },
        steps = listOf("Keep the phone on your machine", "Switch the machine on", "Press the yellow button"),
        learn = "Check my machine", learnAgain = "Learn again", show = "Show Mistri the problem",
        details = "Show technical details", hideDetails = "Hide technical details",
        says = "Mistri says", looking = "Looking at your machine...",
        send = "Send to mechanic", listen = "Listen again",
        canBeWrong = "AI can be wrong. When in doubt, ask a mechanic.",
        retake = "Take another photo", back = "Back",
        findMechanic = "Find a mechanic near me",
    )
    Lang.HINDI -> Words(
        tagline = "आपकी जेब में मशीन का डॉक्टर",
        status = {
            when (it) {
                Status.NO_BASELINE -> "शुरू करें" to "तीन आसान कदम"
                Status.LEARNING -> "सुन रहा हूँ..." to "मशीन चलने दें। फ़ोन को न छुएँ।"
                Status.NORMAL -> "सब ठीक है" to "आपकी मशीन सही चल रही है"
                Status.CHECKING -> "एक मिनट" to "कुछ अलग लग रहा है। मैं देखता हूँ।"
                Status.ALERT -> "दिक्कत मिली" to "मशीन बंद करें और जाँच करें"
                Status.STOPPED -> "मशीन बंद है" to "चालू होने पर मैं फिर देखूँगा"
            }
        },
        steps = listOf("फ़ोन मशीन पर रखें", "मशीन चालू करें", "पीला बटन दबाएँ"),
        learn = "मेरी मशीन जाँचो", learnAgain = "फिर से सीखो", show = "Mistri को दिक्कत दिखाएँ",
        details = "तकनीकी जानकारी देखें", hideDetails = "तकनीकी जानकारी छुपाएँ",
        says = "Mistri कहता है", looking = "आपकी मशीन देख रहा हूँ...",
        send = "मिस्त्री को भेजें", listen = "फिर से सुनें",
        canBeWrong = "AI गलत हो सकता है। शक हो तो मिस्त्री से पूछें।",
        retake = "दूसरी फ़ोटो लें", back = "वापस",
        findMechanic = "पास का मिस्त्री ढूँढें",
    )
    Lang.TAMIL -> Words(
        tagline = "உங்க மெஷினுக்கு ஒரு டாக்டர்",
        status = {
            when (it) {
                Status.NO_BASELINE -> "ஆரம்பிக்கலாம்" to "மூணு ஈஸியான steps"
                Status.LEARNING -> "கேக்குறேன்..." to "மெஷின் ஓடட்டும். போனை தொடாதீங்க."
                Status.NORMAL -> "எல்லாம் நல்லா இருக்கு" to "உங்க மெஷின் சரியா ஓடுது"
                Status.CHECKING -> "ஒரு நிமிஷம்" to "ஏதோ வித்தியாசமா இருக்கு. பாக்குறேன்."
                Status.ALERT -> "பிரச்சனை இருக்கு" to "மெஷினை off பண்ணி பாருங்க"
                Status.STOPPED -> "மெஷின் off-ல இருக்கு" to "திரும்ப ஓடும்போது பாக்குறேன்"
            }
        },
        steps = listOf("போனை மெஷின் மேல வைங்க", "மெஷினை on பண்ணுங்க", "மஞ்சள் button-ஐ அழுத்துங்க"),
        learn = "என் மெஷினை check பண்ணு", learnAgain = "மறுபடி கத்துக்கோ", show = "Mistri-க்கு காட்டுங்க",
        details = "Technical details பாருங்க", hideDetails = "Technical details மறைங்க",
        says = "Mistri சொல்றது", looking = "உங்க மெஷினை பாக்குறேன்...",
        send = "மெக்கானிக்குக்கு அனுப்புங்க", listen = "மறுபடி கேளுங்க",
        canBeWrong = "AI தப்பா சொல்லலாம். சந்தேகம் இருந்தா மெக்கானிக்கை கேளுங்க.",
        retake = "இன்னொரு photo எடுங்க", back = "பின்னாடி",
        findMechanic = "பக்கத்துல மெக்கானிக் தேடுங்க",
    )
}

@Composable
fun MistriScreen(
    status: Status,
    live: Analysis?,
    baseline: Analysis?,
    score: Float,
    sampleRate: Float,
    secondsLeft: Int,
    learnSeconds: Int,
    note: String,
    onLearn: () -> Unit,
    onShow: () -> Unit,
    lang: Lang,
    onLang: (Lang) -> Unit,
    ownerNumber: String,
    smsNote: String,
    onOwner: () -> Unit,
) {
    val w = words(lang)
    val (title, message) = w.status(status)
    val target = when (status) {
        Status.NO_BASELINE -> Yellow
        Status.LEARNING -> Palette.Blue
        Status.NORMAL -> Palette.Green
        Status.CHECKING -> Palette.Amber
        Status.ALERT -> Palette.Red
        Status.STOPPED -> Palette.Grey
    }
    val color by animateColorAsState(target, tween(500), label = "status")
    var details by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            // The whole screen takes on the status colour, so it can be read from across the room.
            .background(lerp(Background, color, 0.10f))
            .background(Brush.verticalGradient(listOf(color.copy(alpha = 0.22f), Color.Transparent)))
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Image(painterResource(R.drawable.mistri_logo), contentDescription = null, modifier = Modifier.size(48.dp))
            Column {
                Text("Mistri", color = Ink, fontSize = 28.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold)
                Text(w.tagline, color = Muted, fontSize = 13.sp)
            }
        }
        LanguagePicker(lang, onLang)
        // The ▶ circle is a start button too. Only before learning, so a stray tap later can't wipe what Mistri learned.
        StatusOrb(status, color, secondsLeft, learnSeconds, onTap = if (status == Status.NO_BASELINE) onLearn else null, tapLabel = w.learn)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, color = Ink, fontSize = 32.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(message, color = Color(0xFF374151), fontSize = 17.sp, lineHeight = 25.sp, textAlign = TextAlign.Center)
        }
        if (note.isNotEmpty()) Text(note, color = Palette.ErrorText, textAlign = TextAlign.Center)

        if (status == Status.NO_BASELINE) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Surface, RoundedCornerShape(20.dp))
                    .border(1.dp, Palette.Line, RoundedCornerShape(20.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                w.steps.forEachIndexed { i, step ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(30.dp).background(Yellow, CircleShape), contentAlignment = Alignment.Center) {
                            Text("${i + 1}", color = Ink, fontWeight = FontWeight.Bold)
                        }
                        Text(step, color = Ink, fontSize = 16.sp)
                    }
                }
            }
        }

        when (status) {
            Status.LEARNING -> Unit
            Status.NO_BASELINE -> {
                BigButton(w.learn, Yellow, Ink, onLearn)
                GhostButton(w.show, onShow)
            }
            Status.ALERT -> {
                BigButton(w.show, Palette.Red, Color.White, onShow)
                GhostButton(w.learnAgain, onLearn)
            }
            else -> {
                GhostButton(w.show, onShow)
                GhostButton(w.learnAgain, onLearn)
            }
        }

        if (status != Status.LEARNING) {
            val o = ownerWords(lang)
            GhostButton(if (ownerNumber.isEmpty()) o.off else o.on(ownerNumber), onOwner)
        }
        if (smsNote.isNotEmpty()) Text(smsNote, color = Ink, fontSize = 15.sp, textAlign = TextAlign.Center)

        Text(
            if (details) w.hideDetails else w.details,
            color = Muted,
            fontSize = 14.sp,
            modifier = Modifier
                .clip(CircleShape)
                .clickable { details = !details }
                .padding(horizontal = 16.dp, vertical = 10.dp),
        )
        if (details) {
            Spectrum(live, baseline)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Stat("Strength", live?.let { "%.3f".format(it.rms) } ?: "-")
                Stat("Peak", live?.let { "%.0f Hz".format(it.peakHz) } ?: "-")
                Stat("Change", if (baseline != null) "%.1f".format(score) else "-")
                Stat("Sensor", if (sampleRate > 0) "%.0f Hz".format(sampleRate) else "-")
            }
        }
    }
}

@Composable
private fun LanguagePicker(lang: Lang, onLang: (Lang) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Surface, CircleShape)
            .border(1.dp, Palette.Line, CircleShape)
            .padding(4.dp),
    ) {
        for (option in Lang.entries) {
            val selected = option == lang
            Box(
                Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(CircleShape)
                    .background(if (selected) Yellow else Color.Transparent)
                    .clickable { onLang(option) },
                contentAlignment = Alignment.Center,
            ) {
                Text(option.label, color = Ink, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
            }
        }
    }
}

/** The big circle. It breathes faster as things get worse, and fills up while learning. */
@Composable
private fun StatusOrb(status: Status, color: Color, secondsLeft: Int, learnSeconds: Int, onTap: (() -> Unit)?, tapLabel: String) {
    val period = when (status) {
        Status.ALERT -> 900
        Status.CHECKING -> 1300
        else -> 2400
    }
    val wave by rememberInfiniteTransition(label = "orb").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(period, easing = LinearEasing), RepeatMode.Restart),
        label = "wave",
    )
    val progress by animateFloatAsState(
        1f - secondsLeft / learnSeconds.toFloat(),
        tween(1000, easing = LinearEasing),
        label = "progress",
    )
    val tap = if (onTap == null) Modifier else Modifier.clip(CircleShape).clickable(onClickLabel = tapLabel, role = Role.Button, onClick = onTap)
    Box(Modifier.size(230.dp).then(tap), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val core = size.minDimension * 0.34f
            val room = size.minDimension / 2 - core
            if (status != Status.STOPPED) {
                for (i in 0..1) {
                    val p = (wave + i * 0.5f) % 1f
                    drawCircle(color.copy(alpha = 0.35f * (1f - p)), radius = core + room * p)
                }
            }
            drawCircle(Brush.radialGradient(listOf(color, color.copy(alpha = 0.7f))), radius = core)
            if (status == Status.LEARNING) {
                val r = core + 10.dp.toPx()
                drawArc(
                    color, startAngle = -90f, sweepAngle = 360f * progress, useCenter = false,
                    topLeft = center - Offset(r, r), size = Size(r * 2, r * 2),
                    style = Stroke(6.dp.toPx(), cap = StrokeCap.Round),
                )
            }
        }
        val symbol = when (status) {
            Status.NO_BASELINE -> "▶"
            Status.LEARNING -> "$secondsLeft"
            Status.NORMAL -> "✓"
            Status.CHECKING -> "?"
            Status.ALERT -> "!"
            Status.STOPPED -> "■"
        }
        // Dark symbol on yellow, white on the darker status colours, for contrast.
        Text(symbol, color = if (status == Status.NO_BASELINE) Ink else Color.White, fontSize = if (status == Status.STOPPED) 54.sp else 72.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = Ink, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
        Text(label, color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun Spectrum(live: Analysis?, baseline: Analysis?) {
    Text("Live vibration (orange) vs healthy (green), 0-100 Hz", color = Muted, fontSize = 13.sp)
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(200.dp)
            .background(Surface, RoundedCornerShape(16.dp))
            .border(1.dp, Palette.Line, RoundedCornerShape(16.dp))
            .padding(10.dp)
    ) {
        for (i in 1..3) {
            val gx = size.width * i / 4
            drawLine(Palette.Line, Offset(gx, 0f), Offset(gx, size.height))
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
        trace(baseline, Palette.Green)
        trace(live, Palette.Amber)
    }
}
