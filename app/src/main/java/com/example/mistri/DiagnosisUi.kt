package com.example.mistri

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

sealed interface Diagnosis {
    data object Working : Diagnosis
    data class Ready(val text: String) : Diagnosis
    data class Failed(val message: String) : Diagnosis
}

@Composable
fun DiagnosisScreen(
    state: Diagnosis,
    lang: Lang,
    onSend: (String) -> Unit,
    onListen: (String) -> Unit,
    onFindMechanic: () -> Unit,
    onRetake: () -> Unit,
    onClose: () -> Unit,
) {
    val w = words(lang)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Palette.Background)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(w.says, color = Palette.Ink, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Palette.Card, RoundedCornerShape(24.dp))
                .border(1.dp, Palette.Line, RoundedCornerShape(24.dp))
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            when (state) {
                Diagnosis.Working -> {
                    CircularProgressIndicator(color = Palette.Amber)
                    Text(w.looking, color = Palette.Ink, fontSize = 18.sp)
                }
                is Diagnosis.Ready -> Text(state.text, color = Palette.Ink, fontSize = 20.sp, lineHeight = 31.sp)
                is Diagnosis.Failed -> Text(state.message, color = Palette.ErrorText, fontSize = 18.sp)
            }
        }
        if (state is Diagnosis.Ready) {
            BigButton(w.send, Palette.Green, Color.White) { onSend(state.text) }
            GhostButton(w.listen) { onListen(state.text) }
            Text(w.canBeWrong, color = Palette.Muted, fontSize = 13.sp)
        }
        if (state != Diagnosis.Working) {
            GhostButton(w.findMechanic, onFindMechanic)
            BigButton(askWords(lang).askAgain, Palette.Yellow, Palette.Ink, onRetake)
        }
        GhostButton(w.back, onClose)
    }
}

@Composable
fun BigButton(label: String, container: Color, content: Color, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = container, contentColor = content),
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp),
    ) {
        Text(label, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}

/** The quieter button: white with a thin outline, for everything that isn't the main action. */
@Composable
fun GhostButton(label: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = Palette.Card, contentColor = Palette.Ink),
        border = BorderStroke(1.5.dp, Palette.Line),
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp),
    ) {
        Text(label, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    }
}

