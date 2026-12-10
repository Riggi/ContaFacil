package com.upiicsa.contafacil.util

import android.util.Log

/**
 * Logger ligero y seguro para pruebas JVM y diagnóstico en Logcat (filtro: ContaFacil).
 * Nunca registra credenciales, claves ni binarios completos.
 */
object AppLog {
    const val TAG = "ContaFacil"

    fun i(category: String, message: String) {
        runCatching { Log.i(TAG, "[$category] $message") }
    }

    fun w(category: String, message: String) {
        runCatching { Log.w(TAG, "[$category] $message") }
    }
}
