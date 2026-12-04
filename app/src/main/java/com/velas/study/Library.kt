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

import androidx.core.content.FileProvider
import androidx.compose.foundation.text.selection.SelectionContainer

@Composable fun Library(nav: NavController) {
    val ctx = LocalContext.current
    val docs by Graph.dao.docs().collectAsState(emptyList())
    var q by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch(Dispatchers.IO) {
            val name = ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(c.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)) else null
            } ?: "documento.pdf"
            val dir = File(ctx.filesDir, "docs").apply { mkdirs() }
            val f = File(dir, "${System.currentTimeMillis()}.pdf")
            ctx.contentResolver.openInputStream(uri)?.use { i -> f.outputStream().use { o -> i.copyTo(o) } }
            Graph.dao.insDoc(Doc(name = name, path = f.absolutePath))
        }
    }
    Screen("Biblioteca", nav, actions = {
        TextButton({ ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://notebooklm.google.com"))) }) { Text("NotebookLM") }
        TextButton({ pick.launch(arrayOf("application/pdf")) }) { Text("+ PDF") }
    }) { pad ->
        Column(Modifier.padding(pad).padding(12.dp)) {
            OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), placeholder = { Text("Buscar documento…") }, singleLine = true)
            Spacer(Modifier.height(8.dp))
            if (docs.isEmpty()) Text("Importa tu primer PDF con «+ PDF».")
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(docs.filter { it.name.contains(q, true) }) { d ->
                    Card(Modifier.fillMaxWidth().clickable { nav.navigate("pdf/${d.id}") }) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("📄 ${d.name}", Modifier.weight(1f))
                            TextButton({ scope.launch { Graph.dao.upDoc(d.copy(fav = !d.fav)) } }) { Text(if (d.fav) "★" else "☆") }
                            TextButton({
                                val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", File(d.path))
                                val i = Intent(Intent.ACTION_SEND).apply { type = "application/pdf"; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                                ctx.startActivity(Intent.createChooser(i, "Compartir (p. ej. NotebookLM)"))
                            }) { Text("↗") }
                            TextButton({ scope.launch(Dispatchers.IO) { File(d.path).delete(); Graph.dao.delDoc(d) } }) { Text("✕") }
                        }
                    }
                }
            }
        }
    }
}

@Composable fun PdfScreen(nav: NavController, id: Long) {
    val doc by produceState<Doc?>(null) { value = Graph.dao.docById(id) }
    val d = doc
    Screen(d?.name ?: "PDF", nav) { pad ->
        if (d == null) Box(Modifier.padding(pad)) { Text("Cargando…") } else PdfBody(d, pad)
    }
}

@Composable fun PdfBody(d: Doc, pad: PaddingValues) {
    val renderer = remember(d.id) { PdfRenderer(ParcelFileDescriptor.open(File(d.path), ParcelFileDescriptor.MODE_READ_ONLY)) }
    DisposableEffect(renderer) { onDispose { try { renderer.close() } catch (_: Exception) {} } }
    val state = rememberLazyListState(d.lastPage.coerceIn(0, (renderer.pageCount - 1).coerceAtLeast(0)))
    DisposableEffect(Unit) { onDispose { val p = state.firstVisibleItemIndex; CoroutineScope(Dispatchers.IO).launch { Graph.dao.upDoc(d.copy(lastPage = p)) } } }
    var out by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var q by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    fun run(prompt: String, asCards: Boolean = false) {
        if (busy) return
        busy = true; out = "Analizando con IA…"
        scope.launch {
            val r = Gemini.askPdf(d.path, prompt)
            if (asCards) {
                val cards = parsePairs(r)
                cards.forEach { (a, b) -> Graph.dao.insFlash(Flash(q = a, a = b)) }
                out = if (cards.isEmpty()) r else "✅ ${cards.size} fichas creadas. Ve a «Fichas» para repasarlas."
            } else out = r
            busy = false
        }
    }

    Column(Modifier.padding(pad)) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AssistChip({ run("Resume este documento por secciones y capítulos. Indica entre paréntesis las páginas de origen.") }, { Text("Resumen") })
            AssistChip({ run("Lista los conceptos clave, definiciones y fórmulas importantes como glosario, citando páginas.") }, { Text("Glosario") })
            AssistChip({ run("Crea 10 preguntas de selección múltiple sobre el documento. Al final da las respuestas correctas con una breve explicación y la página.") }, { Text("Cuestionario") })
            AssistChip({ run("Crea 12 fichas de estudio del documento. Responde SOLO con líneas con el formato: pregunta::respuesta", true) }, { Text("Fichas") })
        }
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(q, { q = it }, Modifier.weight(1f), placeholder = { Text("Pregunta sobre este PDF…") }, singleLine = true)
            Spacer(Modifier.width(6.dp))
            Button({ if (q.isNotBlank()) run("Responde usando únicamente este documento e indica las páginas. Si la información no está en el documento, dilo. Pregunta: $q") }) { Text("Ir") }
        }
        if (out.isNotBlank()) Card(Modifier.fillMaxWidth().padding(8.dp).heightIn(max = 260.dp)) {
            Column {
                Box(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(10.dp)) { SelectionContainer { Text(out) } }
                TextButton({ out = "" }) { Text("Cerrar") }
            }
        }
        LazyColumn(Modifier.weight(1f), state = state) { items(renderer.pageCount) { i -> PdfPage(renderer, i) } }
    }
}

@Composable fun PdfPage(r: PdfRenderer, i: Int) {
    val bmp by produceState<Bitmap?>(null, i) {
        value = withContext(Dispatchers.IO) {
            try {
                synchronized(r) {
                    r.openPage(i).use { p ->
                        val w = 1080; val h = (w * p.height / p.width.toFloat()).toInt()
                        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); b.eraseColor(android.graphics.Color.WHITE)
                        p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY); b
                    }
                }
            } catch (e: Exception) { null }
        }
    }
    val b = bmp
    if (b != null) Image(b.asImageBitmap(), "Página ${i + 1}", Modifier.fillMaxWidth().padding(2.dp), contentScale = ContentScale.FillWidth)
    else Box(Modifier.fillMaxWidth().height(400.dp))
}

fun parsePairs(text: String): List<Pair<String, String>> = text.lines().mapNotNull { l ->
    val p = l.split("::")
    if (p.size >= 2 && p[0].isNotBlank() && p[1].isNotBlank()) p[0].trim().removePrefix("-").removePrefix("*").trim() to p.drop(1).joinToString("::").trim() else null
}
