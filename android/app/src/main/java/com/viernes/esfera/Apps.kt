package com.viernes.esfera

import android.content.Context
import android.content.Intent
import java.text.Normalizer

/** Busca una app instalada en el móvil por su nombre ("claude", "whatsapp"…). Devuelve (nombre, intent para abrirla). */
object Apps {
    private fun normal(t: String) = Normalizer.normalize(t.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}"), "").replace(Regex("[^a-z0-9 ]"), "").trim()

    fun buscar(c: Context, nombre: String): Pair<String, Intent>? {
        val q = normal(nombre).removePrefix("app ").removeSuffix(" app").trim()
        if (q.isEmpty()) return null
        val pm = c.packageManager
        val apps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.loadLabel(pm).toString() to it.activityInfo.packageName }
        // primero nombre exacto, luego que empiece igual, luego que lo contenga
        val elegida = apps.firstOrNull { normal(it.first) == q }
            ?: apps.firstOrNull { normal(it.first).startsWith(q) }
            ?: apps.firstOrNull { normal(it.first).contains(q) }
            ?: apps.firstOrNull { q.contains(normal(it.first)) && normal(it.first).length >= 4 }
            ?: return null
        val i = pm.getLaunchIntentForPackage(elegida.second)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) ?: return null
        return elegida.first to i
    }
}
