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

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.flow.map

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { VelasTheme { App() } }
    }
}

@Composable fun VelasTheme(content: @Composable () -> Unit) {
    val scheme = if (isSystemInDarkTheme()) darkColorScheme(primary = Color(0xFF8AB4F8)) else lightColorScheme(primary = Color(0xFF1A56DB))
    MaterialTheme(colorScheme = scheme, content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun Screen(title: String, nav: NavController?, actions: @Composable RowScope.() -> Unit = {}, content: @Composable (PaddingValues) -> Unit) {
    val start = remember { System.currentTimeMillis() }
    DisposableEffect(Unit) {
        onDispose {
            val m = ((System.currentTimeMillis() - start) / 60000).toInt()
            if (m >= 1) CoroutineScope(Dispatchers.IO).launch { Graph.dao.insSession(Session(kind = "uso", minutes = m)) }
        }
    }
    Scaffold(topBar = {
        TopAppBar(title = { Text(title) }, actions = actions, navigationIcon = {
            if (nav != null) IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Atrás") }
        })
    }, content = content)
}

@Composable fun TextDialog(title: String, hint: String, onOk: (String) -> Unit, onDismiss: () -> Unit) {
    var t by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) },
        text = { OutlinedTextField(t, { t = it }, label = { Text(hint) }) },
        confirmButton = { TextButton({ if (t.isNotBlank()) onOk(t.trim()) }) { Text("Aceptar") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar") } })
}

@Composable fun App() {
    val nav = rememberNavController()
    NavHost(nav, "home") {
        composable("home") { Home(nav) }
        composable("tutor") { Tutor(nav) }
        composable("library") { Library(nav) }
        composable("pdf/{id}") { PdfScreen(nav, it.arguments!!.getString("id")!!.toLong()) }
        composable("notebooks") { Notebooks(nav) }
        composable("nb/{id}") { NotebookScreen(nav, it.arguments!!.getString("id")!!.toLong()) }
        composable("math") { MathScreen(nav) }
        composable("cards") { Cards(nav) }
        composable("planner") { Planner(nav) }
        composable("mindmap") { MindMap(nav) }
        composable("research") { Research(nav) }
        composable("progress") { Progress(nav) }
        composable("settings") { SettingsScreen(nav) }
    }
}

@Composable fun Home(nav: NavController) {
    val flashes by Graph.dao.flashes().collectAsState(emptyList())
    val tasks by Graph.dao.tasks().collectAsState(emptyList())
    val docs by Graph.dao.docs().collectAsState(emptyList())
    val now = System.currentTimeMillis()
    val tiles = listOf("tutor" to "🤖 Tutor IA", "library" to "📚 Biblioteca y PDF", "notebooks" to "✏️ Cuadernos", "math" to "➗ Matemáticas",
        "cards" to "🗂️ Fichas", "planner" to "📅 Planificador", "mindmap" to "🧠 Mapas conceptuales", "research" to "🔎 Investigación y vídeos",
        "progress" to "📈 Progreso", "settings" to "⚙️ Ajustes")
    Screen("Velas Study", null) { pad ->
        Column(Modifier.padding(pad).padding(12.dp)) {
            Text("Tu universidad inteligente en el bolsillo", fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text("Fichas por repasar: ${flashes.count { it.due <= now }} · Tareas pendientes: ${tasks.count { !it.done }} · Documentos: ${docs.size}")
            if (Graph.key().isBlank()) {
                Spacer(Modifier.height(8.dp))
                Card(onClick = { nav.navigate("settings") }, Modifier.fillMaxWidth()) { Text("⚠️ Falta tu clave de Gemini. Toca para configurarla.", Modifier.padding(12.dp)) }
            }
            Spacer(Modifier.height(12.dp))
            LazyVerticalGrid(GridCells.Fixed(2), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(tiles) { (route, label) ->
                    Card(onClick = { nav.navigate(route) }, Modifier.height(90.dp)) {
                        Box(Modifier.fillMaxSize().padding(8.dp), contentAlignment = Alignment.Center) { Text(label, fontWeight = FontWeight.SemiBold) }
                    }
                }
            }
        }
    }
}

@Composable fun SettingsScreen(nav: NavController) {
    var key by remember { mutableStateOf(Graph.key()) }
    var model by remember { mutableStateOf(Graph.prefs.getString("model", "") ?: "") }
    var yt by remember { mutableStateOf(Graph.ytKey()) }
    var saved by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Screen("Ajustes", nav) { pad ->
        Column(Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Las claves se guardan cifradas en tu teléfono (no van dentro de la APK).")
            OutlinedTextField(key, { key = it }, label = { Text("Clave API de Gemini") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(model, { model = it }, label = { Text("Modelo (vacío = gemini-flash-latest)") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(yt, { yt = it }, label = { Text("Clave YouTube Data API (opcional)") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
            Button({ Graph.prefs.edit().putString("gemini", key.trim()).putString("model", model.trim()).putString("yt", yt.trim()).apply(); saved = true }) { Text("Guardar") }
            if (saved) Text("Guardado ✅")
            HorizontalDivider()
            Button({ scope.launch { Graph.dao.clearChat() } }) { Text("Borrar historial del tutor") }
        }
    }
}
