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
import kotlinx.coroutines.*
import java.io.File
import kotlin.math.*

data class Paper(val title: String, val authors: String, val year: String, val venue: String, val doi: String)
data class Vid(val id: String, val title: String, val channel: String)

@Composable fun Research(nav: NavController) {
    val ctx = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var q by remember { mutableStateOf("") }
    var papers by remember { mutableStateOf(listOf<Paper>()) }
    var vids by remember { mutableStateOf(listOf<Vid>()) }
    var msg by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    fun open(url: String) = ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))

    fun search() {
        if (q.isBlank()) return
        msg = "Buscando…"
        scope.launch {
            try {
                if (tab == 0) {
                    papers = withContext(Dispatchers.IO) {
                        Net.api.works(q).arr("results")?.map { e ->
                            val o = e.asJsonObject
                            Paper(o.str("display_name"),
                                o.arr("authorships")?.take(4)?.joinToString(", ") { a -> a.asJsonObject.obj("author")?.str("display_name") ?: "" } ?: "",
                                o.str("publication_year"), o.obj("primary_location")?.obj("source")?.str("display_name") ?: "", o.str("doi"))
                        } ?: emptyList()
                    }
                    msg = if (papers.isEmpty()) "Sin resultados" else "Fuente: OpenAlex"
                } else {
                    if (Graph.ytKey().isBlank()) { msg = "⚠️ Añade tu clave de YouTube Data API en Ajustes."; return@launch }
                    vids = withContext(Dispatchers.IO) {
                        Net.api.yt(q + " clase explicación", Graph.ytKey()).arr("items")?.mapNotNull { e ->
                            val o = e.asJsonObject; val sn = o.obj("snippet")
                            Vid(o.obj("id")?.str("videoId") ?: return@mapNotNull null, sn?.str("title") ?: "", sn?.str("channelTitle") ?: "")
                        } ?: emptyList()
                    }
                    msg = if (vids.isEmpty()) "Sin resultados" else "Fuente: YouTube"
                }
            } catch (e: Exception) { msg = "Error: ${e.message}" }
        }
    }

    Screen("Investigación y vídeos", nav) { pad ->
        Column(Modifier.padding(pad).padding(12.dp)) {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Artículos") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Vídeos") })
            }
            Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(q, { q = it }, Modifier.weight(1f), singleLine = true, placeholder = { Text("Tema a buscar") })
                Spacer(Modifier.width(6.dp)); Button(::search) { Text("Buscar") }
            }
            if (msg.isNotBlank()) Text(msg)
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (tab == 0) items(papers) { p ->
                    Card(Modifier.fillMaxWidth().clickable(enabled = p.doi.isNotBlank()) { open(p.doi) }) {
                        Column(Modifier.padding(10.dp)) {
                            Text(p.title, fontWeight = FontWeight.SemiBold)
                            Text("${p.authors} · ${p.year}")
                            if (p.venue.isNotBlank()) Text(p.venue)
                            Text(if (p.doi.isBlank()) "Sin DOI" else p.doi, fontSize = 12.sp)
                        }
                    }
                } else items(vids) { v ->
                    Card(Modifier.fillMaxWidth().clickable { open("https://www.youtube.com/watch?v=${v.id}") }) {
                        Column(Modifier.padding(10.dp)) { Text("▶ ${v.title}", fontWeight = FontWeight.SemiBold); Text(v.channel) }
                    }
                }
            }
        }
    }
}
