package com.viernes.esfera

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/** La esfera en la pantalla de inicio: al tocarla se abre Viernes escuchando. */
class EsferaWidget : AppWidgetProvider() {
    companion object {
        /** Repinta todas las esferas de la pantalla de inicio (p. ej. al cambiar el color). */
        fun refrescar(c: Context) {
            val mgr = AppWidgetManager.getInstance(c)
            val ids = mgr.getAppWidgetIds(android.content.ComponentName(c, EsferaWidget::class.java))
            EsferaWidget().onUpdate(c, mgr, ids)
        }
    }

    override fun onUpdate(c: Context, mgr: AppWidgetManager, ids: IntArray) {
        val abrir = PendingIntent.getActivity(
            c, 0,
            Intent(c, HablarActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        for (id in ids) {
            val v = RemoteViews(c.packageName, R.layout.widget_esfera)
            v.setOnClickPendingIntent(R.id.raiz, abrir)
            v.setImageViewResource(R.id.orbe, Config.dibujo(Config.color(c)))
            mgr.updateAppWidget(id, v)
        }
    }
}
