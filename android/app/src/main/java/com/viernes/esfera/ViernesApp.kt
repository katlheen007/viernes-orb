package com.viernes.esfera

import android.app.Application
import android.content.Context

/** Guarda el contexto de la app para poder decir el nombre del asistente desde cualquier sitio. */
class ViernesApp : Application() {
    override fun onCreate() { super.onCreate(); ctx = this }
    companion object { lateinit var ctx: Context }
}
