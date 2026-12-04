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
import androidx.compose.ui.draw.clip
import kotlinx.coroutines.*
import java.io.File
import kotlin.math.*

class Ink(val color: Int, val width: Float, val pts: MutableList<Offset> = mutableListOf())

fun serializeInk(l: List<Ink>) = l.joinToString("\n") { s -> "${s.color}|${s.width}|" + s.pts.joinToString(" ") { p -> "${p.x.roundToInt()},${p.y.roundToInt()}" } }
fun parseInk(t: String): List<Ink> = t.lines().mapNotNull { line ->
    val p = line.split("|"); if (p.size < 3) return@mapNotNull null
    val pts = p[2].split(" ").filter { it.contains(",") }.map { xy -> val c = xy.split(","); Offset(c[0].toFloat(), c[1].toFloat()) }
    Ink(p[0].toInt(), p[1].toFloat(), pts.toMutableList())
}

fun DrawScope.drawInk(s: Ink) {
    if (s.pts.isEmpty()) return
    if (s.pts.size == 1) { drawCircle(Color(s.color), s.width / 2, s.pts[0]); return }
    val path = Path(); path.moveTo(s.pts[0].x, s.pts[0].y); s.pts.drop(1).forEach { path.lineTo(it.x, it.y) }
    drawPath(path, Color(s.color), style = DrawStroke(width = s.width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

fun DrawScope.drawPaper(kind: String) {
    if (kind == "blank") return
    val c = Color(0xFFB0C4DE); val step = 64f
    var y = step; while (y < size.height) { drawLine(c, Offset(0f, y), Offset(size.width, y), 1.5f); y += step }
    if (kind == "grid") { var x = step; while (x < size.width) { drawLine(c, Offset(x, 0f), Offset(x, size.height), 1.5f); x += step } }
}

fun inkPng(l: List<Ink>, w: Int, h: Int): ByteArray {
    val b = Bitmap.createBitmap(max(w, 1), max(h, 1), Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(b); c.drawColor(android.graphics.Color.WHITE)
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        style = android.graphics.Paint.Style.STROKE; strokeCap = android.graphics.Paint.Cap.ROUND; strokeJoin = android.graphics.Paint.Join.ROUND
    }
    l.forEach { s ->
        paint.color = s.color; paint.strokeWidth = s.width
        if (s.pts.size == 1) c.drawPoint(s.pts[0].x, s.pts[0].y, paint)
        else if (s.pts.size > 1) {
            val p = android.graphics.Path(); p.moveTo(s.pts[0].x, s.pts[0].y); s.pts.drop(1).forEach { p.lineTo(it.x, it.y) }; c.drawPath(p, paint)
        }
    }
    val o = java.io.ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.PNG, 100, o); return o.toByteArray()
}

@Composable fun Notebooks(nav: NavController) {
    val nbs by Graph.dao.notebooks().collectAsState(emptyList())
    var dlg by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Screen("Cuadernos", nav, actions = { TextButton({ dlg = true }) { Text("+ Nuevo") } }) { pad ->
        LazyColumn(Modifier.padding(pad).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(nbs) { n ->
                Card(Modifier.fillMaxWidth().clickable { nav.navigate("nb/${n.id}") }) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("📓 ${n.title}", Modifier.weight(1f))
                        TextButton({ scope.launch { Graph.dao.delPagesOf(n.id); Graph.dao.delNb(n) } }) { Text("✕") }
                    }
                }
            }
        }
    }
    if (dlg) TextDialog("Nuevo cuaderno", "Título", { t -> scope.launch { Graph.dao.insNb(Notebook(title = t)) }; dlg = false }, { dlg = false })
}

@Composable fun NotebookScreen(nav: NavController, nbId: Long) {
    val pages by Graph.dao.pages(nbId).collectAsState(emptyList())
    var idx by remember { mutableIntStateOf(0) }
    var paper by remember { mutableStateOf("grid") }
    val strokes = remember { mutableStateListOf<Ink>() }
    var tick by remember { mutableIntStateOf(0) }
    var tool by remember { mutableStateOf("pen") }
    var color by remember { mutableIntStateOf(Color.Black.toArgb()) }
    var width by remember { mutableFloatStateOf(6f) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var out by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val page = pages.getOrNull(idx.coerceIn(0, (pages.size - 1).coerceAtLeast(0)))

    LaunchedEffect(Unit) { if (Graph.dao.pagesOnce(nbId).isEmpty()) Graph.dao.insPage(NbPage(notebookId = nbId)) }
    LaunchedEffect(page?.id) { strokes.clear(); page?.let { strokes.addAll(parseInk(it.strokes)); paper = it.paper }; tick++ }

    fun save() { page?.let { p -> scope.launch { Graph.dao.upPage(p.copy(strokes = serializeInk(strokes), paper = paper)) } } }
    fun erase(o: Offset) { strokes.removeAll { s -> s.pts.any { (it - o).getDistance() < 30f } } }
    fun ai(prompt: String) {
        if (busy || strokes.isEmpty()) { out = "Escribe algo en la hoja primero."; return }
        busy = true; out = "Leyendo tu hoja…"
        scope.launch {
            val png = withContext(Dispatchers.Default) { inkPng(strokes.toList(), size.width, size.height) }
            out = Gemini.ask(listOf("user" to prompt), Gemini.SYS, "image/png" to png); busy = false
        }
    }

    Screen("Cuaderno", nav, actions = {
        TextButton({ scope.launch { Graph.dao.insPage(NbPage(notebookId = nbId, paper = paper)); idx = pages.size } }) { Text("+ Hoja") }
        TextButton({ page?.let { p -> scope.launch { Graph.dao.delPage(p); idx = 0 } } }) { Text("Borrar hoja") }
    }) { pad ->
        Column(Modifier.padding(pad)) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                pages.forEachIndexed { i, _ -> FilterChip(i == idx.coerceAtMost(pages.size - 1), { idx = i }, { Text("${i + 1}") }) }
                VerticalDividerSpacer()
                FilterChip(tool == "pen", { tool = "pen" }, { Text("✏️") })
                FilterChip(tool == "eraser", { tool = "eraser" }, { Text("🧽") })
                listOf(Color.Black, Color(0xFF1A56DB), Color(0xFFD32F2F), Color(0xFF2E7D32)).forEach { c ->
                    Box(Modifier.size(30.dp).clip(CircleShape).background(c).clickable { color = c.toArgb(); tool = "pen" })
                }
                Slider(width, { width = it }, Modifier.width(110.dp), valueRange = 2f..20f)
                TextButton({ strokes.removeLastOrNull(); tick++; save() }) { Text("↶") }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("blank" to "Blanca", "lined" to "Rayada", "grid" to "Cuadriculada").forEach { (k, n) -> FilterChip(paper == k, { paper = k; save() }, { Text(n) }) }
                AssistChip({ ai("Esto es un procedimiento matemático escrito a mano. Reconócelo, comprueba cada paso, indica dónde ocurre el primer error, por qué es un error y cómo corregirlo. Responde en texto plano en español.") }, { Text("Revisar con IA") })
                AssistChip({ ai("Transcribe fielmente el texto manuscrito de esta imagen a texto digital. Devuelve solo la transcripción.") }, { Text("A texto") })
            }
            Canvas(Modifier.weight(1f).fillMaxWidth().background(Color.White).onSizeChanged { size = it }
                .pointerInput(tool, color, width) {
                    detectDragGestures(
                        onDragStart = { o -> if (tool == "pen") strokes.add(Ink(color, width, mutableListOf(o))) else erase(o); tick++ },
                        onDrag = { ch, _ -> ch.consume(); val p = ch.position; if (tool == "pen") strokes.lastOrNull()?.pts?.add(p) else erase(p); tick++ },
                        onDragEnd = { save() }, onDragCancel = { save() })
                }) {
                if (tick < 0) return@Canvas
                drawPaper(paper); strokes.forEach { drawInk(it) }
            }
            if (out.isNotBlank()) Card(Modifier.fillMaxWidth().padding(6.dp).heightIn(max = 220.dp)) {
                Column {
                    Box(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(10.dp)) { Text(out) }
                    TextButton({ out = "" }) { Text("Cerrar") }
                }
            }
        }
    }
}

@Composable fun VerticalDividerSpacer() { Spacer(Modifier.width(8.dp)) }
