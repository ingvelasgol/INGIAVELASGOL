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

class CalcParser(val s: String, val deg: Boolean) {
    var i = 0
    fun peek(): Char { while (i < s.length && s[i] == ' ') i++; return if (i < s.length) s[i] else '\u0000' }
    fun expr(): Double {
        var v = term()
        while (true) { when (peek()) { '+' -> { i++; v += term() }; '-' -> { i++; v -= term() }; else -> return v } }
    }
    fun term(): Double {
        var v = pow()
        while (true) { when (peek()) { '*' -> { i++; v *= pow() }; '/' -> { i++; v /= pow() }; else -> return v } }
    }
    fun pow(): Double { val b = unary(); if (peek() == '^') { i++; return b.pow(pow()) }; return b }
    fun unary(): Double {
        if (peek() == '-') { i++; return -unary() }
        if (peek() == '+') { i++; return unary() }
        return atom()
    }
    fun atom(): Double {
        val c = peek()
        if (c == '(') { i++; val v = expr(); if (peek() != ')') error("Falta )"); i++; return v }
        if (c.isDigit() || c == '.') {
            val st = i; while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
            return s.substring(st, i).toDouble()
        }
        if (c.isLetter()) {
            val st = i; while (i < s.length && s[i].isLetter()) i++
            val n = s.substring(st, i)
            if (n == "pi") return PI
            if (n == "e") return E
            if (peek() != '(') error("Falta ( tras $n")
            i++; val a = expr(); if (peek() != ')') error("Falta )"); i++
            val r = if (deg) a * PI / 180 else a
            return when (n) {
                "sin" -> sin(r); "cos" -> cos(r); "tan" -> tan(r)
                "sqrt" -> sqrt(a); "ln" -> ln(a); "log" -> log10(a); "abs" -> abs(a)
                else -> error("Función desconocida: $n")
            }
        }
        error("Expresión inválida")
    }
}

object Calc {
    fun eval(s: String, deg: Boolean): Double {
        val p = CalcParser(s, deg); val v = p.expr()
        if (p.peek() != '\u0000') error("Sobra texto")
        return v
    }
    fun fmt(d: Double): String { val s = if (d == floor(d) && abs(d) < 1e15) d.toLong().toString() else "%.10g".format(d).trimEnd('0').trimEnd('.'); return s }
}
