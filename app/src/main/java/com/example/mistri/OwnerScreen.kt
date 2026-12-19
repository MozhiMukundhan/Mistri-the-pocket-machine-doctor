package com.example.mistri

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private const val EXIT_SECONDS = 30

class OwnerWords(
    val title: String,
    val hint: String,
    val number: String,
    val save: String,
    val test: String,
    val turnOff: String,
    val off: String,
    val on: (String) -> String,
    val badNumber: String,
    val noPermission: String,
    val sending: String,
    val sent: String,
    val failed: String,
    val exitTitle: String,
    val exitMessage: String,
    val exitCountdown: (Int) -> String,
    val stay: String,
    val exit: String,
)

fun ownerWords(lang: Lang): OwnerWords = when (lang) {
    Lang.ENGLISH -> OwnerWords(
        title = "Alert the owner",
        hint = "Mistri sends an SMS if a problem lasts 10 seconds, or if this phone's battery is low. This phone needs a SIM with signal. SMS charges may apply.",
        number = "Owner's mobile number",
        save = "Save number", test = "Send a test SMS", turnOff = "Turn off SMS alerts",
        off = "Alert the owner by SMS", on = { "SMS alerts go to $it" },
        badNumber = "Enter a mobile number with at least 10 digits.",
        noPermission = "Mistri needs SMS permission. Allow it in Settings > Apps > Mistri > Permissions.",
        sending = "Sending SMS...", sent = "SMS sent.",
        failed = "SMS could not be sent. Check the SIM, signal and balance.",
        exitTitle = "Do you really want to exit?",
        exitMessage = "Mistri will stop watching and forget this machine.",
        exitCountdown = { "Staying open in $it seconds" },
        stay = "Stay", exit = "Exit",
    )
    Lang.HINDI -> OwnerWords(
        title = "मालिक को बताएँ",
        hint = "दिक्कत 10 सेकंड तक रहे या इस फ़ोन की बैटरी कम हो, तो Mistri SMS भेजता है। इस फ़ोन में सिग्नल वाला SIM चाहिए। SMS का पैसा लग सकता है।",
        number = "मालिक का मोबाइल नंबर",
        save = "नंबर सेव करें", test = "टेस्ट SMS भेजें", turnOff = "SMS अलर्ट बंद करें",
        off = "मालिक को SMS से बताएँ", on = { "SMS अलर्ट $it पर जाएँगे" },
        badNumber = "कम से कम 10 अंकों का मोबाइल नंबर डालें।",
        noPermission = "Mistri को SMS की अनुमति चाहिए। Settings > Apps > Mistri > Permissions में अनुमति दें।",
        sending = "SMS भेज रहा हूँ...", sent = "SMS भेज दिया।",
        failed = "SMS नहीं जा सका। SIM, सिग्नल और बैलेंस देखें।",
        exitTitle = "क्या आप सच में बाहर जाना चाहते हैं?",
        exitMessage = "Mistri निगरानी बंद कर देगा और इस मशीन को भूल जाएगा।",
        exitCountdown = { "$it सेकंड में ऐप खुला रहेगा" },
        stay = "रुकें", exit = "बाहर जाएँ",
    )
    Lang.TAMIL -> OwnerWords(
        title = "ஓனருக்கு சொல்லுங்க",
        hint = "பிரச்சனை 10 செகண்ட் நீடிச்சா, இல்ல இந்த போன்ல சார்ஜ் கம்மியானா, Mistri SMS அனுப்பும். இந்த போன்ல சிக்னல் இருக்கிற SIM வேணும். SMS-க்கு காசு ஆகலாம்.",
        number = "ஓனரோட மொபைல் நம்பர்",
        save = "நம்பரை சேமிங்க", test = "டெஸ்ட் SMS அனுப்புங்க", turnOff = "SMS எச்சரிக்கையை நிறுத்துங்க",
        off = "ஓனருக்கு SMS அனுப்புங்க", on = { "SMS எச்சரிக்கை $it-க்கு போகும்" },
        badNumber = "குறைஞ்சது 10 இலக்க மொபைல் நம்பர் போடுங்க.",
        noPermission = "Mistri-க்கு SMS அனுமதி வேணும். Settings > Apps > Mistri > Permissions-ல அனுமதி கொடுங்க.",
        sending = "SMS அனுப்புறேன்...", sent = "SMS அனுப்பியாச்சு.",
        failed = "SMS போகல. SIM, சிக்னல், பேலன்ஸ் பாருங்க.",
        exitTitle = "நிஜமாவே வெளிய போகணுமா?",
        exitMessage = "Mistri கவனிக்கிறதை நிறுத்தி, இந்த மெஷினை மறந்துடும்.",
        exitCountdown = { "$it செகண்ட்ல app திறந்தே இருக்கும்" },
        stay = "இருங்க", exit = "வெளிய போங்க",
    )
}

@Composable
fun OwnerScreen(
    lang: Lang,
    saved: String,
    note: String,
    onSave: (String) -> Unit,
    onTest: () -> Unit,
    onTurnOff: () -> Unit,
    onBack: () -> Unit,
) {
    val w = ownerWords(lang)
    var number by rememberSaveable { mutableStateOf(saved) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Palette.Background)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(w.title, color = Palette.Ink, fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold)
        Text(w.hint, color = Palette.Muted, fontSize = 16.sp, lineHeight = 24.sp)
        OutlinedTextField(
            value = number,
            onValueChange = { number = it.take(20) },
            label = { Text(w.number) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            shape = RoundedCornerShape(16.dp),
            textStyle = TextStyle(fontSize = 20.sp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Palette.Ink,
                unfocusedTextColor = Palette.Ink,
                focusedBorderColor = Palette.Amber,
                unfocusedBorderColor = Palette.Line,
                focusedLabelColor = Palette.Ink,
                unfocusedLabelColor = Palette.Muted,
                cursorColor = Palette.Amber,
                focusedContainerColor = Palette.Card,
                unfocusedContainerColor = Palette.Card,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        if (saved.isNotEmpty()) Text(w.on(saved), color = Palette.Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        if (note.isNotEmpty()) Text(note, color = Palette.Ink, fontSize = 16.sp, lineHeight = 24.sp)
        BigButton(w.save, Palette.Yellow, Palette.Ink) { onSave(number) }
        if (saved.isNotEmpty()) {
            GhostButton(w.test, onTest)
            GhostButton(w.turnOff) {
                number = ""
                onTurnOff()
            }
        }
        GhostButton(words(lang).back, onBack)
    }
}

/** Asks before closing. With no answer for 30 seconds, Mistri stays open. */
@Composable
fun ExitDialog(lang: Lang, watching: Boolean, onStay: () -> Unit, onExit: () -> Unit) {
    val w = ownerWords(lang)
    var left by remember { mutableIntStateOf(EXIT_SECONDS) }
    LaunchedEffect(Unit) {
        while (left > 0) {
            delay(1000)
            left--
        }
        onStay()
    }
    AlertDialog(
        onDismissRequest = onStay,
        containerColor = Palette.Card,
        title = { Text(w.exitTitle, color = Palette.Ink, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (watching) Text(w.exitMessage, color = Palette.Ink, fontSize = 16.sp)
                Text(w.exitCountdown(left), color = Palette.Muted, fontSize = 15.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = onStay) { Text(w.stay, color = Palette.Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onExit) { Text(w.exit, color = Palette.ErrorText, fontSize = 18.sp) }
        },
    )
}
