package com.viernes.esfera

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.text.Html
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.webkit.MimeTypeMap
import android.webkit.WebView
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import kotlin.concurrent.thread

/**
 * Abre un documento de tu carpeta VIERNES (guion, cotización, web, PDF…) para revisarlo y compartirlo.
 * Lo trae del Mac si está despierto (lo más reciente) o de GitHub si no.
 */
class DocumentoActivity : Activity() {
    companion object {
        fun abrir(c: Context, d: Etiquetas.Doc) {
            c.startActivity(Intent(c, DocumentoActivity::class.java).putExtra("ruta", d.ruta).putExtra("ref", d.ref))
        }
        private val TEXTO = setOf("md", "txt", "json", "csv", "log", "srt")
        private val IMAGEN = setOf("png", "jpg", "jpeg", "webp", "gif")
    }

    private lateinit var tema: Tema
    private lateinit var cuerpo: LinearLayout
    private lateinit var botones: LinearLayout
    private var archivo: File? = null
    private var textoPlano: String? = null

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tema = Tema.actual(this); tema.barras(this)
        val ruta = intent.getStringExtra("ruta") ?: run { finish(); return }
        val ref = intent.getStringExtra("ref") ?: "main"
        val nombre = ruta.substringAfterLast('/')
        val ext = nombre.substringAfterLast('.', "").lowercase()

        val cabecera = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(40), dp(16), dp(6))
            addView(TextView(context).apply {
                text = "‹"; textSize = 30f; setTextColor(tema.texto); setPadding(dp(4), 0, dp(16), dp(4))
                contentDescription = "Volver"; setOnClickListener { finish() }
            })
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(TextView(context).apply { text = bonito(nombre); textSize = 19f; setTextColor(tema.texto); typeface = tema.titulo; maxLines = 2 })
                addView(TextView(context).apply { text = ruta.substringBeforeLast('/', ""); textSize = 12f; setTextColor(tema.suave); maxLines = 1 })
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        botones = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(dp(16), dp(6), dp(16), dp(10)) }
        cuerpo = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        cuerpo.addView(TextView(this).apply {
            text = "Abriendo…"; textSize = 15f; setTextColor(tema.suave); gravity = Gravity.CENTER; setPadding(0, dp(60), 0, 0)
        })
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(tema.fondo)
            addView(cabecera)
            addView(HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false; addView(botones) })
            addView(cuerpo, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        })

        val app = applicationContext
        thread {
            val bytes = (if (ref == "main" && Config.listo(app)) Mac.archivo(app, ruta) else null)
                ?: Github.leer(app, ruta, ref)
                ?: (if (ref != "main") Github.leer(app, ruta, "main") else null)
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                if (bytes == null) { error("No consigo abrir este documento. Si es muy nuevo, puede que aún no haya llegado a GitHub: prueba en unos minutos."); return@runOnUiThread }
                val dir = File(cacheDir, "compartir").apply { mkdirs() }
                archivo = File(dir, nombre).apply { writeBytes(bytes) }
                mostrar(ruta, ext, bytes)
            }
        }
    }

    private fun bonito(n: String) = n.substringBeforeLast('.')
        .replace(Regex("^\\d{4}-\\d{2}-\\d{2}_"), "").replace('_', ' ').replace('-', ' ')
        .replaceFirstChar { it.uppercase() }

    private fun error(t: String) {
        cuerpo.removeAllViews()
        cuerpo.addView(TextView(this).apply { text = t; textSize = 15f; setTextColor(tema.suave); gravity = Gravity.CENTER; setPadding(dp(24), dp(60), dp(24), 0) })
    }

    private fun boton(t: String, principal: Boolean = false, f: () -> Unit) {
        botones.addView(Button(this).apply { text = t; tema.estilizar(this, principal); setOnClickListener { f() } },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8) })
    }

    private fun mostrar(ruta: String, ext: String, bytes: ByteArray) {
        cuerpo.removeAllViews()
        when {
            ext in TEXTO -> {
                val t = String(bytes)
                textoPlano = t
                cuerpo.addView(ScrollView(this).apply {
                    addView(TextView(context).apply {
                        text = if (ext == "md") markdown(t) else t
                        textSize = 16f; setTextColor(tema.texto); setLineSpacing(0f, 1.3f); setTextIsSelectable(true)
                        setPadding(dp(20), dp(8), dp(20), dp(40))
                    })
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT))
            }
            ext == "html" || ext == "htm" -> {
                textoPlano = null
                cuerpo.addView(WebView(this).apply {
                    settings.javaScriptEnabled = true
                    loadDataWithBaseURL("https://raw.githubusercontent.com/${Config.repo(this@DocumentoActivity)}/main/${ruta.substringBeforeLast('/', "")}/",
                        String(bytes), "text/html", "utf-8", null)
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT))
            }
            ext in IMAGEN -> {
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let { bmp ->
                    cuerpo.addView(ImageView(this).apply { setImageBitmap(bmp); adjustViewBounds = true; setPadding(dp(12), dp(12), dp(12), dp(12)) })
                } ?: error("No consigo mostrar esta imagen.")
            }
            else -> {
                cuerpo.addView(TextView(this).apply {
                    text = "Este archivo (.$ext) se ve mejor en otra app.\nToca «Abrir con…» o compártelo directamente."
                    textSize = 15f; setTextColor(tema.suave); gravity = Gravity.CENTER; setPadding(dp(24), dp(60), dp(24), 0)
                })
            }
        }
        boton("Compartir", principal = true) { compartir() }
        if (textoPlano != null) boton("Copiar") {
            getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(ruta, textoPlano))
            android.widget.Toast.makeText(this, "Copiado", android.widget.Toast.LENGTH_SHORT).show()
        }
        if (ext !in TEXTO) boton("Abrir con…") { abrirCon() }
        boton("Pedir cambios") {
            startActivity(Intent(this, ChatActivity::class.java).putExtra("texto", "Sobre «$ruta»: "))
        }
    }

    /** Markdown sencillo: títulos, negritas, cursivas y viñetas. */
    private fun markdown(t: String): CharSequence {
        val html = t.lines().joinToString("<br>") { l ->
            var x = Html.escapeHtml(l)
            x = when {
                x.startsWith("# ") -> "<big><big><b>${x.drop(2)}</b></big></big>"
                x.startsWith("## ") -> "<big><b>${x.drop(3)}</b></big>"
                x.startsWith("### ") -> "<b>${x.drop(4)}</b>"
                x.startsWith("- ") || x.startsWith("* ") -> "&nbsp;&nbsp;•&nbsp;${x.drop(2)}"
                x.trim() == "---" -> "<font color='#888888'>──────────</font>"
                else -> x
            }
            x.replace(Regex("\\*\\*(.+?)\\*\\*"), "<b>$1</b>").replace(Regex("(?<![*\\w])\\*(?!\\s)(.+?)\\*(?!\\w)"), "<i>$1</i>")
        }
        return Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY)
    }

    private fun uri() = archivo?.let { Uri.parse("content://${Archivos.AUTORIDAD}/${Uri.encode(it.name)}") }

    private fun tipo(): String = archivo?.extension?.lowercase()?.let {
        if (it == "md") "text/markdown" else MimeTypeMap.getSingleton().getMimeTypeFromExtension(it)
    } ?: "application/octet-stream"

    private fun compartir() {
        val u = uri() ?: return
        val i = Intent(Intent.ACTION_SEND).apply {
            // los textos se comparten como texto (WhatsApp, correo…) y además como archivo
            if (textoPlano != null) { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, textoPlano) }
            else { type = tipo(); putExtra(Intent.EXTRA_STREAM, u); clipData = ClipData.newRawUri("", u) }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(i, "Compartir"))
    }

    private fun abrirCon() {
        val u = uri() ?: return
        try {
            startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(u, tipo()).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        } catch (_: Exception) {
            android.widget.Toast.makeText(this, "No hay ninguna app para abrir esto", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
}

/** Entrega a otras apps (compartir / abrir con…) los documentos descargados en cache/compartir. Solo lectura. */
class Archivos : ContentProvider() {
    companion object { val AUTORIDAD = BuildConfig.APPLICATION_ID + ".archivos" }

    private fun archivo(u: Uri): File? {
        val dir = File(context!!.cacheDir, "compartir")
        val f = File(dir, u.lastPathSegment ?: return null)
        return if (f.canonicalPath.startsWith(dir.canonicalPath + File.separator) && f.exists()) f else null
    }

    override fun onCreate() = true
    override fun getType(u: Uri): String? = archivo(u)?.extension?.lowercase()?.let {
        if (it == "md") "text/markdown" else MimeTypeMap.getSingleton().getMimeTypeFromExtension(it)
    }
    override fun openFile(u: Uri, mode: String): ParcelFileDescriptor? =
        archivo(u)?.let { ParcelFileDescriptor.open(it, ParcelFileDescriptor.MODE_READ_ONLY) }

    override fun query(u: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? {
        val f = archivo(u) ?: return null
        return MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)).apply { addRow(arrayOf<Any>(f.name, f.length())) }
    }
    override fun insert(u: Uri, v: ContentValues?): Uri? = null
    override fun delete(u: Uri, s: String?, a: Array<out String>?) = 0
    override fun update(u: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0
}
