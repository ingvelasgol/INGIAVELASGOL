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

import androidx.compose.foundation.text.selection.SelectionContainer

// ---------- MATEMÁTICAS ----------
@Composable fun MathScreen(nav: NavController) {
    var tab by remember { mutableIntStateOf(0) }
    Screen("Matemáticas", nav) { pad ->
        Column(Modifier.padding(pad)) {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Calculadora") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Resolver") })
            }
            if (tab == 0) CalcTab() else SolveTab()
        }
    }
}

@Composable fun CalcTab() {
    var expr by remember { mutableStateOf("") }
    var res by remember { mutableStateOf("") }
    var deg by remember { mutableStateOf(true) }
    val hist = remember { mutableStateListOf<String>() }
    val rows = listOf(listOf("sin(", "cos(", "tan(", "ln(", "log("), listOf("sqrt(", "^", "(", ")", "pi"),
        listOf("7", "8", "9", "/", "⌫"), listOf("4", "5", "6", "*", "C"), listOf("1", "2", "3", "-", "."), listOf("0", "e", "abs(", "+", "="))
    fun press(k: String) {
        when (k) {
            "C" -> { expr = ""; res = "" }
            "⌫" -> expr = expr.dropLast(1)
            "=" -> try { val r = Calc.fmt(Calc.eval(expr, deg)); hist.add(0, "$expr = $r"); res = r; expr = r } catch (e: Exception) { res = "Error: ${e.message}" }
            else -> expr += k
        }
    }
    Column(Modifier.padding(10.dp)) {
        OutlinedTextField(expr, { expr = it }, Modifier.fillMaxWidth(), label = { Text("Expresión") }, singleLine = true)
        Text(res, fontWeight = FontWeight.Bold, modifier = Modifier.padding(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) { Switch(deg, { deg = it }); Text(if (deg) " Grados" else " Radianes") }
        rows.forEach { r ->
            Row(Modifier.fillMaxWidth()) {
                r.forEach { k -> Button({ press(k) }, Modifier.weight(1f).padding(2.dp), contentPadding = PaddingValues(0.dp)) { Text(k) } }
            }
        }
        Text("Historial", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
        LazyColumn { items(hist) { Text(it, Modifier.clickable { expr = it.substringAfter("= ") }.padding(2.dp)) } }
    }
}

@Composable fun SolveTab() {
    val ctx = LocalContext.current
    var q by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf("Aprendizaje") }
    var img by remember { mutableStateOf<Pair<String, ByteArray>?>(null) }
    var out by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch(Dispatchers.IO) {
            val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            if (bytes != null) img = (ctx.contentResolver.getType(uri) ?: "image/jpeg") to bytes
        }
    }
    val extra = mapOf(
        "Aprendizaje" to "Da explicaciones detalladas y pistas.",
        "Examen" to "NO reveles la solución: da solo una pista y pide que el estudiante lo intente primero.",
        "Práctica" to "Resuelve y después propón 3 problemas similares para practicar.",
        "Corrección" to "El estudiante escribió su procedimiento: detecta el primer error, explica por qué y cómo corregirlo.")
    Column(Modifier.padding(10.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), label = { Text("Escribe el ejercicio (ej. 2x+3=11)") })
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            extra.keys.forEach { k -> FilterChip(mode == k, { mode = k }, { Text(k) }) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton({ pick.launch("image/*") }) { Text(if (img != null) "📷 Foto lista" else "📷 Foto") }
            Button({
                if (busy || (q.isBlank() && img == null)) return@Button
                busy = true; out = "Resolviendo…"
                scope.launch {
                    val p = "Resuelve paso a paso: 1) Ejercicio original 2) Datos 3) Fórmula 4) Procedimiento con operaciones intermedias y justificación 5) Resultado final 6) Comprobación. " +
                        "Escribe las fórmulas en texto plano, sin LaTeX. Modo ${mode}: ${extra[mode]} Ejercicio: $q"
                    out = Gemini.ask(listOf("user" to p), Gemini.SYS, img); busy = false
                }
            }) { Text("Resolver") }
        }
        if (out.isNotBlank()) SelectionContainer { Text(out) }
    }
}

// ---------- FICHAS ----------
@Composable fun Cards(nav: NavController) {
    val all by Graph.dao.flashes().collectAsState(emptyList())
    val now = System.currentTimeMillis()
    val due = all.filter { it.due <= now }
    var tab by remember { mutableIntStateOf(0) }
    var show by remember { mutableStateOf(false) }
    var dlg by remember { mutableStateOf("") }
    var qa by remember { mutableStateOf("" to "") }
    var msg by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    fun review(c: Flash, g: Int) {
        val t = System.currentTimeMillis()
        val ease = when (g) { 0 -> max(1.3, c.ease - 0.2); 2 -> c.ease + 0.15; else -> c.ease }
        val iv = when (g) { 0 -> 0; 1 -> if (c.interval == 0) 1 else (c.interval * ease).roundToInt(); else -> if (c.interval == 0) 3 else (c.interval * ease * 1.3).roundToInt() }
        val nd = if (iv == 0) t + 10 * 60_000L else t + iv * 86_400_000L
        scope.launch {
            Graph.dao.upFlash(c.copy(interval = iv, ease = ease, due = nd, reviews = c.reviews + 1))
            Graph.dao.insSession(Session(kind = "flashcard", correct = if (g == 0) 0 else 1, total = 1)); show = false
        }
    }

    Screen("Fichas", nav, actions = {
        TextButton({ dlg = "add" }) { Text("+ Nueva") }
        TextButton({ dlg = "ai" }) { Text("Crear con IA") }
    }) { pad ->
        Column(Modifier.padding(pad).padding(12.dp)) {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Repasar (${due.size})") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Todas (${all.size})") })
            }
            if (msg.isNotBlank()) Text(msg)
            Spacer(Modifier.height(10.dp))
            if (tab == 0) {
                val c = due.firstOrNull()
                if (c == null) Text("No tienes fichas pendientes 🎉") else {
                    Card(Modifier.fillMaxWidth()) { Text(c.q, Modifier.padding(20.dp), fontWeight = FontWeight.Bold) }
                    Spacer(Modifier.height(8.dp))
                    if (!show) Button({ show = true }) { Text("Mostrar respuesta") } else {
                        Card(Modifier.fillMaxWidth()) { Text(c.a, Modifier.padding(20.dp)) }
                        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton({ review(c, 0) }) { Text("Otra vez") }
                            Button({ review(c, 1) }) { Text("Bien") }
                            OutlinedButton({ review(c, 2) }) { Text("Fácil") }
                        }
                    }
                }
            } else LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(all) { c -> Card(Modifier.fillMaxWidth()) { Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text(c.q, fontWeight = FontWeight.SemiBold); Text(c.a) }
                    TextButton({ scope.launch { Graph.dao.delFlash(c) } }) { Text("✕") }
                } } }
            }
        }
    }
    if (dlg == "add") AlertDialog(onDismissRequest = { dlg = "" }, title = { Text("Nueva ficha") },
        text = { Column { OutlinedTextField(qa.first, { qa = it to qa.second }, label = { Text("Pregunta") }); OutlinedTextField(qa.second, { qa = qa.first to it }, label = { Text("Respuesta") }) } },
        confirmButton = { TextButton({ if (qa.first.isNotBlank() && qa.second.isNotBlank()) { scope.launch { Graph.dao.insFlash(Flash(q = qa.first.trim(), a = qa.second.trim())) }; qa = "" to ""; dlg = "" } }) { Text("Guardar") } },
        dismissButton = { TextButton({ dlg = "" }) { Text("Cancelar") } })
    if (dlg == "ai") TextDialog("Fichas con IA", "Tema (ej. Fotosíntesis)", { t ->
        dlg = ""; msg = "Generando…"
        scope.launch {
            val r = Gemini.quick("Crea 10 fichas de estudio sobre: $t. Responde SOLO con líneas en el formato: pregunta::respuesta")
            val l = parsePairs(r); l.forEach { (a, b) -> Graph.dao.insFlash(Flash(q = a, a = b)) }
            msg = if (l.isEmpty()) r else "✅ ${l.size} fichas creadas"
        }
    }, { dlg = "" })
}

// ---------- PLANIFICADOR ----------
@Composable fun Planner(nav: NavController) {
    val tasks by Graph.dao.tasks().collectAsState(emptyList())
    var dlg by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(java.time.LocalDate.now().toString()) }
    var exam by remember { mutableStateOf(false) }
    var goal by remember { mutableStateOf("") }
    var days by remember { mutableStateOf("15") }
    var msg by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    Screen("Planificador", nav, actions = { TextButton({ dlg = true }) { Text("+ Tarea") } }) { pad ->
        Column(Modifier.padding(pad).padding(12.dp)) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Plan automático con IA", fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(goal, { goal = it }, Modifier.fillMaxWidth(), label = { Text("Ej. examen de matemáticas (álgebra, funciones)") })
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(days, { days = it.filter(Char::isDigit) }, Modifier.width(100.dp), label = { Text("Días") }, singleLine = true)
                        Button({
                            if (goal.isBlank()) return@Button
                            msg = "Generando plan…"
                            scope.launch {
                                val r = Gemini.quick("Hoy es ${java.time.LocalDate.now()}. Crea un plan de estudio de ${days.ifBlank { "7" }} días para: $goal. Incluye temas, ejercicios, repasos y simulacros. Responde SOLO con una tarea por línea con el formato: yyyy-MM-dd|tarea")
                                var n = 0
                                r.lines().forEach { l -> val p = l.split("|"); if (p.size >= 2 && Regex("\\d{4}-\\d{2}-\\d{2}").matches(p[0].trim())) { Graph.dao.insTask(Task(title = p[1].trim(), due = p[0].trim())); n++ } }
                                msg = if (n == 0) r else "✅ $n tareas añadidas"
                            }
                        }) { Text("Generar plan") }
                    }
                    if (msg.isNotBlank()) Text(msg)
                }
            }
            Spacer(Modifier.height(8.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(tasks) { t ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(t.done, { scope.launch { Graph.dao.upTask(t.copy(done = it)) } })
                        Text("${if (t.exam) "📝 " else ""}${t.title}  ${t.due}", Modifier.weight(1f))
                        TextButton({ scope.launch { Graph.dao.delTask(t) } }) { Text("✕") }
                    }
                }
            }
        }
    }
    if (dlg) AlertDialog(onDismissRequest = { dlg = false }, title = { Text("Nueva tarea") },
        text = { Column {
            OutlinedTextField(title, { title = it }, label = { Text("Título") })
            OutlinedTextField(date, { date = it }, label = { Text("Fecha (yyyy-MM-dd)") })
            Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(exam, { exam = it }); Text("Es un examen") }
        } },
        confirmButton = { TextButton({ if (title.isNotBlank()) { scope.launch { Graph.dao.insTask(Task(title = title.trim(), due = date.trim(), exam = exam)) }; title = ""; dlg = false } }) { Text("Guardar") } },
        dismissButton = { TextButton({ dlg = false }) { Text("Cancelar") } })
}

// ---------- MAPAS CONCEPTUALES ----------
fun flatten(nodes: List<MNode>): List<Pair<MNode, Int>> {
    val out = mutableListOf<Pair<MNode, Int>>()
    fun go(pid: Long, d: Int) { nodes.filter { it.parentId == pid }.forEach { out.add(it to d); go(it.id, d + 1) } }
    go(0, 0); return out
}
fun subtreeIds(nodes: List<MNode>, id: Long): List<Long> = listOf(id) + nodes.filter { it.parentId == id }.flatMap { subtreeIds(nodes, it.id) }

@Composable fun MindMap(nav: NavController) {
    val nodes by Graph.dao.nodes().collectAsState(emptyList())
    var dlg by remember { mutableStateOf("") }
    var parent by remember { mutableLongStateOf(0L) }
    var msg by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    Screen("Mapas conceptuales", nav, actions = {
        TextButton({ dlg = "ai" }) { Text("Crear con IA") }
        TextButton({ scope.launch { Graph.dao.clearNodes() } }) { Text("Vaciar") }
    }) { pad ->
        Column(Modifier.padding(pad).padding(12.dp)) {
            if (msg.isNotBlank()) Text(msg)
            if (nodes.isEmpty()) Button({ parent = 0; dlg = "node" }) { Text("+ Concepto central") }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(flatten(nodes)) { (n, d) ->
                    Row(Modifier.padding(start = (d * 20).dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.small, modifier = Modifier.weight(1f)) { Text(n.text, Modifier.padding(8.dp)) }
                        TextButton({ parent = n.id; dlg = "node" }) { Text("+") }
                        TextButton({ scope.launch { Graph.dao.delNodes(subtreeIds(nodes, n.id)) } }) { Text("✕") }
                    }
                }
            }
        }
    }
    if (dlg == "node") TextDialog("Nuevo concepto", "Texto", { t -> scope.launch { Graph.dao.insNode(MNode(parentId = parent, text = t)) }; dlg = "" }, { dlg = "" })
    if (dlg == "ai") TextDialog("Mapa con IA", "Tema (ej. La Revolución Industrial)", { t ->
        dlg = ""; msg = "Generando…"
        scope.launch {
            val r = Gemini.quick("Crea un mapa conceptual de: $t (concepto central, antecedentes, causas, características, consecuencias, personajes, fechas). Responde SOLO con un esquema en viñetas '- ' con 2 espacios de sangría por nivel, máximo 3 niveles; la primera línea es el concepto central.")
            val stack = mutableListOf<Long>(); var n = 0
            Graph.dao.clearNodes()
            r.lines().filter { it.trim().startsWith("-") || it.trim().startsWith("*") }.forEach { l ->
                val depth = ((l.length - l.trimStart().length) / 2).coerceAtMost(stack.size)
                val text = l.trim().trimStart('-', '*').trim()
                if (text.isNotBlank()) {
                    val pid = if (depth == 0) 0L else stack[depth - 1]
                    val id = Graph.dao.insNode(MNode(parentId = pid, text = text))
                    while (stack.size > depth) stack.removeAt(stack.size - 1)
                    stack.add(id); n++
                }
            }
            msg = if (n == 0) r else "✅ $n nodos creados"
        }
    }, { dlg = "" })
}

// ---------- PROGRESO ----------
@Composable fun Progress(nav: NavController) {
    val ses by Graph.dao.sessions().collectAsState(emptyList())
    val tasks by Graph.dao.tasks().collectAsState(emptyList())
    val flashes by Graph.dao.flashes().collectAsState(emptyList())
    var report by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val zone = java.time.ZoneId.systemDefault()
    val today = java.time.LocalDate.now()
    val days = (6 downTo 0).map { today.minusDays(it.toLong()) }
    val perDay = days.map { d -> ses.filter { it.kind == "uso" && java.time.Instant.ofEpochMilli(it.ts).atZone(zone).toLocalDate() == d }.sumOf { it.minutes } }
    val reviews = ses.filter { it.kind == "flashcard" }
    val acc = if (reviews.isEmpty()) 0 else reviews.sumOf { it.correct } * 100 / reviews.size
    val totalMin = ses.filter { it.kind == "uso" }.sumOf { it.minutes }
    val stats = "Minutos de estudio totales: $totalMin. Repasos de fichas: ${reviews.size}, acierto $acc%. Fichas totales: ${flashes.size}. Tareas completadas: ${tasks.count { it.done }} de ${tasks.size}. Minutos por día (última semana): ${perDay.joinToString(",")}."
    Screen("Progreso", nav) { pad ->
        Column(Modifier.padding(pad).padding(12.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("⏱️ Tiempo de estudio: $totalMin min")
            Text("🗂️ Repasos de fichas: ${reviews.size} · acierto $acc%")
            Text("✅ Tareas: ${tasks.count { it.done }}/${tasks.size}")
            Text("Última semana (min/día)", fontWeight = FontWeight.SemiBold)
            Row(Modifier.height(120.dp).fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceEvenly) {
                perDay.forEachIndexed { i, m ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.width(22.dp).height(min(m * 2, 100).dp).background(MaterialTheme.colorScheme.primary))
                        Text("${days[i].dayOfMonth}", fontSize = 11.sp)
                    }
                }
            }
            Button({ report = "Analizando…"; scope.launch { report = Gemini.quick("Analiza este rendimiento de estudio y da 4 recomendaciones concretas y breves. Datos reales (no inventes otros): $stats") } }) { Text("Informe con IA") }
            if (report.isNotBlank()) SelectionContainer { Text(report) }
        }
    }
}
