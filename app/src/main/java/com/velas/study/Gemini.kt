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

import android.util.Base64
import com.google.gson.JsonObject
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.*
import retrofit2.http.Path

fun JsonObject.str(k: String): String = get(k)?.takeIf { it.isJsonPrimitive }?.asString ?: ""
fun JsonObject.obj(k: String): JsonObject? = get(k)?.takeIf { it.isJsonObject }?.asJsonObject
fun JsonObject.arr(k: String) = get(k)?.takeIf { it.isJsonArray }?.asJsonArray

interface Api {
    @POST("v1beta/models/{model}:generateContent")
    suspend fun gen(@Path("model") model: String, @Header("x-goog-api-key") key: String, @Body body: Map<String, @JvmSuppressWildcards Any>): JsonObject
    @GET("https://api.openalex.org/works")
    suspend fun works(@Query("search") q: String, @Query("per-page") n: Int = 10): JsonObject
    @GET("https://www.googleapis.com/youtube/v3/search")
    suspend fun yt(@Query("q") q: String, @Query("key") key: String, @Query("part") part: String = "snippet", @Query("type") type: String = "video", @Query("maxResults") n: Int = 10): JsonObject
}

object Net {
    val api: Api = Retrofit.Builder().baseUrl("https://generativelanguage.googleapis.com/")
        .addConverterFactory(GsonConverterFactory.create()).build().create(Api::class.java)
}

object Gemini {
    const val SYS = "Eres Velas, un tutor académico en español. No inventes datos, autores, DOI ni referencias; si no sabes algo, dilo."

    suspend fun ask(history: List<Pair<String, String>>, system: String = SYS, attach: Pair<String, ByteArray>? = null): String =
        withContext(Dispatchers.IO) {
            val key = Graph.key()
            if (key.isBlank()) return@withContext "⚠️ Configura tu clave de Gemini en Ajustes."
            if (attach != null && attach.second.size > 18_000_000) return@withContext "⚠️ El archivo es demasiado grande para enviarlo (máx. ~18 MB)."
            try {
                val contents = history.mapIndexed { i, (role, text) ->
                    val parts = mutableListOf<Any>(mapOf("text" to text))
                    if (attach != null && i == history.lastIndex)
                        parts.add(mapOf("inline_data" to mapOf("mime_type" to attach.first, "data" to Base64.encodeToString(attach.second, Base64.NO_WRAP))))
                    mapOf("role" to role, "parts" to parts)
                }
                val body = mapOf<String, Any>(
                    "system_instruction" to mapOf("parts" to listOf(mapOf("text" to system))),
                    "contents" to contents)
                val r = Net.api.gen(Graph.model(), key, body)
                val parts = r.arr("candidates")?.firstOrNull()?.asJsonObject?.obj("content")?.arr("parts")
                val txt = parts?.joinToString("") { it.asJsonObject.str("text") }
                if (txt.isNullOrBlank()) "La IA no devolvió texto (posible bloqueo de seguridad)." else txt
            } catch (e: HttpException) {
                "Error ${e.code()}: ${e.response()?.errorBody()?.string()?.take(300)}"
            } catch (e: Exception) { "Error de red: ${e.message}" }
        }

    suspend fun quick(prompt: String) = ask(listOf("user" to prompt))
    suspend fun askPdf(path: String, prompt: String) = ask(listOf("user" to prompt),
        "Eres un analista académico. Responde en español usando solo el documento adjunto, cita las páginas y no inventes.",
        "application/pdf" to withContext(Dispatchers.IO) { File(path).readBytes() })
}
