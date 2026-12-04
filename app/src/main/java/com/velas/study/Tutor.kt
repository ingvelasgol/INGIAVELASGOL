package com.velas.study

import android.content.*
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke as DrawStroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.*
import androidx.navigation.NavController
import androidx.compose.foundation.text.selection.SelectionContainer
import kotlinx.coroutines.*
import java.io.File
import kotlin.math.*

import androidx.navigation.NavController
import androidx.compose.foundation.text.selection.SelectionContainer

val MODES = linkedMapOf(
    "Profesor" to "Explica como un docente claro, con ejemplos.",
    "Socrático" to "Enseña mediante preguntas guiadas; no des la respuesta directa de inmediato.",
    "Principiante" to "Explica de forma muy sencilla, con analogías.",
    "Avanzado" to "Explica en profundidad con rigor técnico.",
    "Examen" to "Haz preguntas una a una sin revelar respuestas hasta que el estudiante responda.",
    "Resumen" to "Sintetiza la información de forma estructurada.",
    "Práctica" to "Genera ejercicios graduales y corrígelos.",
    "Corrección" to "Evalúa la respuesta del estudiante, señala errores y explica cómo corregirlos.")

@Composable fun Tutor(nav: NavController) {
    val msgs by Graph.dao.msgs().collectAsState(emptyList())
    val docs by Graph.dao.docs().collectAsState(emptyList())
    var mode by remember { mutableStateOf("Profesor") }
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var attach by remember { mutableStateOf<Doc?>(null) }
    var m1 by remember { mutableStateOf(false) }
    var m2 by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()
    LaunchedEffect(msgs.size) { if (msgs.isNotEmpty()) list.animateScrollToItem(msgs.size - 1) }

    fun send() {
        val t = input.trim(); if (t.isEmpty() || busy) return
        input = ""; busy = true
        scope.launch {
            Graph.dao.insMsg(ChatMsg(role = "user", text = t))
            val hist = Graph.dao.msgsOnce().takeLast(20).map { (if (it.role == "user") "user" else "model") to it.text }.dropWhile { it.first == "model" }
            val bytes = attach?.let { d -> withContext(Dispatchers.IO) { File(d.path).readBytes() } }
            val r = Gemini.ask(hist, Gemini.SYS + " " + MODES[mode], bytes?.let { "application/pdf" to it })
            Graph.dao.insMsg(ChatMsg(role = "model", text = r)); busy = false
        }
    }

    Screen("Tutor IA", nav, actions = { TextButton({ scope.launch { Graph.dao.clearChat() } }) { Text("Borrar") } }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            Row(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box {
                    AssistChip(onClick = { m1 = true }, label = { Text("Modo: $mode") })
                    DropdownMenu(m1, { m1 = false }) { MODES.keys.forEach { k -> DropdownMenuItem(text = { Text(k) }, onClick = { mode = k; m1 = false }) } }
                }
                Box {
                    AssistChip(onClick = { m2 = true }, label = { Text(attach?.let { "PDF: " + it.name.take(14) } ?: "Adjuntar PDF") })
                    DropdownMenu(m2, { m2 = false }) {
                        DropdownMenuItem(text = { Text("Ninguno") }, onClick = { attach = null; m2 = false })
                        docs.forEach { d -> DropdownMenuItem(text = { Text(d.name) }, onClick = { attach = d; m2 = false }) }
                    }
                }
            }
            LazyColumn(Modifier.weight(1f).padding(horizontal = 8.dp), state = list, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(msgs) { m ->
                    val me = m.role == "user"
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (me) Arrangement.End else Arrangement.Start) {
                        Surface(color = if (me) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.medium, modifier = Modifier.widthIn(max = 320.dp)) {
                            SelectionContainer { Text(m.text, Modifier.padding(10.dp)) }
                        }
                    }
                }
                if (busy) item { Text("Pensando…") }
            }
            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(input, { input = it }, Modifier.weight(1f), placeholder = { Text("Pregunta algo…") }, maxLines = 4)
                Spacer(Modifier.width(6.dp))
                Button(::send, enabled = !busy) { Text("Enviar") }
            }
        }
    }
}
