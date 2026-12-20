package com.leafvibe.leafanecdote

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Base commune Leaf : interface vues Android natives, aucune dépendance externe.
 *  Données locales uniquement, journal de crash, thèmes, export/import JSON. */
abstract class LeafBase : Activity() {
    abstract val prefsName: String
    abstract val appTitle: String
    abstract val versionLabel: String
    abstract val defaultAccent: Int
    protected val prefs: SharedPreferences by lazy { getSharedPreferences(prefsName, MODE_PRIVATE) }
    protected var backAction: (() -> Unit)? = null
    private var exportText: String = ""
    private var importCallback: ((String) -> Unit)? = null

    protected val dark: Boolean get() = prefs.getBoolean("ui_dark", true)
    protected val accent: Int get() = ACCENTS.getOrElse(prefs.getInt("ui_accent", -1)) { defaultAccent }
    protected val ts: Float get() = floatArrayOf(0.9f, 1f, 1.15f, 1.3f).getOrElse(prefs.getInt("ui_text", 1)) { 1f }
    protected val bg: Int get() = if (dark) Color.rgb(13, 20, 32) else Color.rgb(244, 247, 242)
    protected val cardBg: Int get() = if (dark) Color.rgb(24, 36, 54) else Color.WHITE
    protected val ink: Int get() = if (dark) Color.WHITE else Color.rgb(24, 34, 28)
    protected val muted: Int get() = if (dark) Color.rgb(178, 192, 208) else Color.rgb(92, 108, 98)
    /** Mode calme : aucune animation. Le mode sûr l'implique. */
    protected val calm: Boolean get() = prefs.getBoolean("ui_calm", false) || prefs.getBoolean("ui_safe", false)
    /** Densité compacte : cartes plus serrées, plus de contenu visible d'un coup. */
    protected val compact: Boolean get() = prefs.getBoolean("ui_compact", false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        installCrashJournal()
    }

    private fun installCrashJournal() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                val stamp = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.FRANCE).format(Date())
                val entry = "$stamp · ${error.javaClass.simpleName} : ${error.message ?: ""}\n" +
                    error.stackTrace.take(6).joinToString("\n") { "  at $it" }
                val old = prefs.getString("crash_journal", "") ?: ""
                prefs.edit().putString("crash_journal", (entry + "\n\n" + old).take(12000)).commit()
            } catch (_: Exception) { }
            previous?.uncaughtException(thread, error)
        }
    }

    @Deprecated("Retour géré par l'écran courant")
    override fun onBackPressed() {
        val action = backAction
        if (action != null) { backAction = null; action() } else super.onBackPressed()
    }

    protected fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    protected fun rounded(fill: Int, radius: Int = 16, stroke: Int? = null): GradientDrawable =
        GradientDrawable().apply {
            setColor(fill); cornerRadius = dp(radius).toFloat()
            if (stroke != null) setStroke(dp(1), stroke)
        }

    protected fun tv(text: String, size: Float = 15f, bold: Boolean = false, color: Int = ink): TextView =
        TextView(this).apply {
            this.text = text; textSize = size * ts; setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(3), 0, dp(3)); setLineSpacing(0f, 1.12f)
        }

    protected fun btn(text: String, primary: Boolean = false, action: () -> Unit): Button =
        Button(this).apply {
            this.text = text; isAllCaps = false; textSize = 14f * ts
            setTextColor(if (primary) Color.WHITE else ink)
            background = rounded(if (primary) accent else cardBg, 14, if (primary) null else accent)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            layoutParams = LinearLayout.LayoutParams(-2, -2).apply { setMargins(0, dp(3), dp(6), dp(3)) }
            setOnClickListener { try { action() } catch (e: Exception) { toast("Oups : " + (e.message ?: e.javaClass.simpleName)) } }
        }

    protected fun wideBtn(text: String, primary: Boolean = false, action: () -> Unit): Button =
        btn(text, primary, action).apply {
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, dp(4), 0, dp(4)) }
        }

    protected fun chip(text: String, selected: Boolean, action: () -> Unit): Button =
        btn(text, selected, action).apply { textSize = 13f * ts }

    protected fun chipRow(items: List<String>, selected: String, onPick: (String) -> Unit): View {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        items.forEach { row.addView(chip(it, it == selected) { onPick(it) }) }
        return HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(row) }
    }

    protected fun card(build: LinearLayout.() -> Unit): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(cardBg, 18)
            setPadding(dp(16), dp(if (compact) 8 else 12), dp(16), dp(if (compact) 8 else 12))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, dp(if (compact) 3 else 5), 0, dp(if (compact) 3 else 5)) }
            build()
        }

    protected fun input(hint: String, value: String = "", numeric: Boolean = false, multi: Boolean = false): EditText =
        EditText(this).apply {
            this.hint = hint; setText(value); setTextColor(ink); setHintTextColor(muted)
            textSize = 15f * ts
            background = rounded(cardBg, 14, accent)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, dp(4), 0, dp(4)) }
            inputType = when {
                numeric -> InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
                multi -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                else -> InputType.TYPE_CLASS_TEXT
            }
            if (multi) minLines = 3
        }

    protected fun onTextChanged(field: EditText, action: (String) -> Unit) {
        field.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) { action(s?.toString() ?: "") }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private val debounceHandler = Handler(Looper.getMainLooper())
    private var debounceToken: Runnable? = null
    /** Comme onTextChanged, mais attend une courte pause de frappe (fluidité). */
    protected fun onTextChangedDebounced(field: EditText, delayMs: Long = 180, action: (String) -> Unit) {
        field.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {
                debounceToken?.let { debounceHandler.removeCallbacks(it) }
                val text = s?.toString() ?: ""
                val token = Runnable { action(text) }
                debounceToken = token
                debounceHandler.postDelayed(token, delayMs)
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    /** Travail lourd hors du fil d'affichage, résultat revenu sur l'écran. */
    protected fun <T> runBackground(work: () -> T, done: (T) -> Unit) {
        Thread {
            val result = try { work() } catch (_: Exception) { null }
            if (result != null) runOnUiThread { if (!isFinishing && !isDestroyed) done(result) }
        }.start()
    }

    /** Écran racine : en-tête + zone défilante. Tout le contenu est visible dès l'entrée. */
    protected fun screen(subtitle: String, build: LinearLayout.() -> Unit) {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(bg)
            setPadding(dp(16), dp(18), dp(16), dp(10))
        }
        root.addView(tv("🌿 $appTitle", 27f, true))
        root.addView(tv(subtitle, 14f, false, muted))
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(6), 0, dp(20)) }
        content.build()
        content.addView(tv("$appTitle · $versionLabel · données 100 % locales, aucun compte", 11f, false, muted).apply { gravity = Gravity.CENTER })
        root.addView(ScrollView(this).apply { addView(content) }, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        if (!calm) {
            root.alpha = 0f; root.translationY = dp(10).toFloat()
            root.animate().alpha(1f).translationY(0f).setDuration(180).start()
        }
    }

    protected fun section(container: LinearLayout, title: String) {
        container.addView(tv(title, 13f, true, accent).apply { setPadding(0, dp(14), 0, dp(2)) })
    }

    protected fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    protected fun shareText(title: String, text: String) {
        try {
            startActivity(Intent.createChooser(
                Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_SUBJECT, title).putExtra(Intent.EXTRA_TEXT, text), "Partager"))
        } catch (_: Exception) { toast("Partage indisponible sur cet appareil.") }
    }

    protected fun copyText(text: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(appTitle, text))
        toast("Copié dans le presse-papiers.")
    }

    protected fun confirm(title: String, message: String, action: () -> Unit) {
        AlertDialog.Builder(this).setTitle(title).setMessage(message)
            .setNegativeButton("Annuler", null)
            .setPositiveButton("Oui") { _, _ -> action() }.show()
    }

    protected fun prompt(title: String, hint: String, initial: String = "", action: (String) -> Unit) {
        val field = input(hint, initial)
        AlertDialog.Builder(this).setTitle(title).setView(field)
            .setNegativeButton("Annuler", null)
            .setPositiveButton("Enregistrer") { _, _ -> action(field.text.toString().trim()) }.show()
    }

    protected fun choose(title: String, options: List<String>, action: (String) -> Unit) {
        AlertDialog.Builder(this).setTitle(title)
            .setItems(options.toTypedArray()) { _, which -> action(options[which]) }.show()
    }

    // ---- Export / import JSON via le sélecteur Android (fichiers originaux intacts) ----
    protected fun exportJson(fileName: String, json: String) {
        exportText = json
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE); type = "application/json"
            putExtra(Intent.EXTRA_TITLE, fileName)
        }
        try { startActivityForResult(intent, REQ_EXPORT) } catch (_: Exception) { toast("Export indisponible.") }
    }

    protected fun importJson(action: (String) -> Unit) {
        importCallback = action
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE); type = "*/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try { startActivityForResult(intent, REQ_IMPORT) } catch (_: Exception) { toast("Sélecteur de fichiers indisponible.") }
    }

    open fun onExtraResult(requestCode: Int, resultCode: Int, data: Intent?): Boolean = false

    @Deprecated("API résultat d'activité")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (onExtraResult(requestCode, resultCode, data)) return
        if (resultCode != RESULT_OK || data?.data == null) return
        val uri: Uri = data.data!!
        try {
            when (requestCode) {
                REQ_EXPORT -> {
                    contentResolver.openOutputStream(uri)?.use { it.write(exportText.toByteArray(Charsets.UTF_8)) }
                    toast("Sauvegarde JSON exportée.")
                }
                REQ_IMPORT -> {
                    val text = contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
                    if (text.isBlank()) toast("Fichier vide ou illisible.") else importCallback?.invoke(text)
                }
            }
        } catch (e: Exception) { toast("Échec : " + (e.message ?: "fichier illisible")) }
    }

    /** Bloc Réglages commun : thème, couleur, taille de texte, journal de crash, mode sûr. */
    protected fun settingsBlock(container: LinearLayout, rebuild: () -> Unit) {
        section(container, "⚙ RÉGLAGES & PERSONNALISATION")
        container.addView(card {
            addView(tv("Apparence", 16f, true))
            val row = LinearLayout(this@LeafBase).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(btn(if (dark) "☀ Thème clair" else "🌙 Thème sombre") {
                prefs.edit().putBoolean("ui_dark", !dark).apply(); rebuild()
            })
            row.addView(btn("A−") {
                prefs.edit().putInt("ui_text", (prefs.getInt("ui_text", 1) - 1).coerceIn(0, 3)).apply(); rebuild()
            })
            row.addView(btn("A+") {
                prefs.edit().putInt("ui_text", (prefs.getInt("ui_text", 1) + 1).coerceIn(0, 3)).apply(); rebuild()
            })
            addView(row)
            addView(tv("Couleur d'accent", 13f, false, muted))
            val colors = LinearLayout(this@LeafBase).apply { orientation = LinearLayout.HORIZONTAL }
            ACCENTS.forEachIndexed { index, color ->
                colors.addView(Button(this@LeafBase).apply {
                    text = if (accent == color) "✓" else "●"; isAllCaps = false
                    setTextColor(if (accent == color) Color.WHITE else color)
                    background = rounded(color, 20)
                    layoutParams = LinearLayout.LayoutParams(dp(44), dp(44)).apply { setMargins(0, dp(3), dp(7), dp(3)) }
                    setOnClickListener { prefs.edit().putInt("ui_accent", index).apply(); rebuild() }
                })
            }
            addView(HorizontalScrollView(this@LeafBase).apply { isHorizontalScrollBarEnabled = false; addView(colors) })
            val safe = prefs.getBoolean("ui_safe", false)
            addView(wideBtn(if (safe) "🛡 Mode sûr : activé (toucher pour désactiver)" else "🛡 Mode sûr : désactivé") {
                prefs.edit().putBoolean("ui_safe", !safe).apply(); rebuild()
            })
            addView(tv("Le mode sûr coupe les effets et garde l'écran simple si quelque chose se ferme.", 12f, false, muted))
            val calmOn = prefs.getBoolean("ui_calm", false)
            addView(wideBtn(if (calmOn) "🍃 Mode calme : activé, aucune animation (toucher pour désactiver)" else "🍃 Mode calme : désactivé (animations légères)") {
                prefs.edit().putBoolean("ui_calm", !calmOn).apply(); rebuild()
            })
            addView(wideBtn(if (compact) "▦ Densité compacte : activée (plus de contenu visible)" else "▦ Densité compacte : désactivée") {
                prefs.edit().putBoolean("ui_compact", !compact).apply(); rebuild()
            })
        })
        container.addView(card {
            addView(tv("🩺 Journal de crash", 16f, true))
            val journal = prefs.getString("crash_journal", "") ?: ""
            addView(tv(if (journal.isBlank()) "Aucun plantage enregistré. Si l'app se ferme, la cause s'écrira ici au lieu de disparaître."
                       else journal.take(1500), 12f, false, muted))
            if (journal.isNotBlank()) {
                val row = LinearLayout(this@LeafBase).apply { orientation = LinearLayout.HORIZONTAL }
                row.addView(btn("Copier le journal") { copyText(journal) })
                row.addView(btn("Effacer") { prefs.edit().remove("crash_journal").apply(); rebuild() })
                addView(row)
            }
        })
    }

    protected fun jsonArrayPref(key: String): JSONArray =
        try { JSONArray(prefs.getString(key, "[]")) } catch (_: Exception) { JSONArray() }

    protected fun saveJsonArrayPref(key: String, array: JSONArray) {
        prefs.edit().putString(key, array.toString()).apply()
    }

    protected fun stringListPref(key: String): MutableList<String> {
        val array = jsonArrayPref(key)
        return (0 until array.length()).map { array.optString(it) }.filter { it.isNotBlank() }.toMutableList()
    }

    protected fun saveStringListPref(key: String, list: List<String>) {
        val array = JSONArray(); list.forEach { array.put(it) }
        saveJsonArrayPref(key, array)
    }

    /** Ancien format historique (StringSet) relu exactement, sans perte ni réordonnancement forcé. */
    protected fun legacyHistory(): List<String> =
        try { prefs.getStringSet("history", emptySet())?.toList() ?: emptyList() } catch (_: Exception) { emptyList() }

    companion object {
        const val REQ_EXPORT = 7101
        const val REQ_IMPORT = 7102
        val ACCENTS = listOf(
            Color.rgb(34, 197, 94), Color.rgb(56, 189, 248), Color.rgb(167, 139, 250),
            Color.rgb(244, 114, 182), Color.rgb(251, 191, 36), Color.rgb(248, 113, 113),
            Color.rgb(45, 212, 191), Color.rgb(251, 146, 60)
        )
    }
}

/** Formatage nombre à la française, sans zéros inutiles. */
fun fmtNum(value: Double): String {
    if (value.isNaN() || value.isInfinite()) return "—"
    val abs = kotlin.math.abs(value)
    val text = when {
        abs != 0.0 && (abs >= 1e12 || abs < 1e-6) -> String.format(Locale.FRANCE, "%.6g", value)
        abs == kotlin.math.floor(abs) && abs < 1e15 -> String.format(Locale.FRANCE, "%,.0f", value)
        else -> String.format(Locale.FRANCE, "%,.6f", value).trimEnd('0').trimEnd(',').trimEnd('.')
    }
    return text
}

fun parseNum(text: String): Double? =
    text.trim().replace(" ", "").replace("\u202F", "").replace(',', '.').toDoubleOrNull()

/** Minuscules sans accents : « geometrie » trouve « Géométrie ». */
fun normalizeText(text: String): String =
    java.text.Normalizer.normalize(text.lowercase(Locale.FRANCE), java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")

fun matchesQuery(haystack: String, query: String): Boolean {
    if (query.isBlank()) return true
    val hay = normalizeText(haystack)
    return normalizeText(query).split(Regex("\\s+")).filter { it.isNotBlank() }.all { hay.contains(it) }
}

const val ANECDOTE_DATA = """
Histoire|La tour Eiffel grandit l'été|Sous l'effet de la chaleur, le fer se dilate : la tour Eiffel peut gagner environ 15 centimètres de hauteur les jours de forte chaleur, et pencher légèrement à l'opposé du Soleil.
Histoire|Cléopâtre et l'iPhone|Cléopâtre a vécu plus près de l'invention de l'iPhone que de la construction de la pyramide de Khéops : environ 2 000 ans la séparent de nous, contre plus de 2 500 ans entre elle et Khéops.
Histoire|Oxford plus vieux que les Aztèques|L'université d'Oxford enseignait déjà vers 1096, alors que la capitale aztèque Tenochtitlan n'a été fondée qu'en 1325.
Histoire|Le premier vol motorisé|Le 17 décembre 1903, les frères Wright ont réalisé le premier vol motorisé contrôlé : 12 secondes et 36,5 mètres pour le premier essai.
Histoire|La Grande Muraille n'est pas visible de l'espace|Contrairement à la légende, la Grande Muraille de Chine n'est pas visible à l'œil nu depuis l'orbite : elle est longue mais très étroite.
Histoire|Un timbre avant le téléphone|Le premier timbre-poste, le Penny Black, date de 1840 au Royaume-Uni, plus de 35 ans avant le brevet du téléphone de Bell en 1876.
Histoire|Les mammouths et les pyramides|Les derniers mammouths vivaient encore sur l'île Wrangel il y a environ 4 000 ans, alors que les pyramides d'Égypte étaient déjà construites.
Histoire|Le code Morse et le SOS|Le signal SOS, choisi en 1906, ne signifie rien à l'origine : c'est simplement une suite facile à reconnaître, trois courts, trois longs, trois courts.
Histoire|La première photo|La plus ancienne photographie conservée, prise par Nicéphore Niépce vers 1827, a demandé une exposition de plusieurs heures.
Histoire|Le métro de Londres pionnier|Le métro de Londres, ouvert en 1863, est le plus ancien métro du monde.
Science|L'eau chaude peut geler plus vite|Dans certaines conditions, l'eau chaude gèle plus vite que l'eau froide : c'est l'effet Mpemba, observé dès l'Antiquité et encore étudié.
Science|Le miel ne périme presque pas|Du miel retrouvé dans des tombes égyptiennes vieilles de plus de 3 000 ans était encore comestible : sa faible teneur en eau empêche les microbes de s'y développer.
Science|La banane est légèrement radioactive|Les bananes contiennent du potassium, dont une petite part est radioactive : la dose est minuscule et sans danger.
Science|Le verre est un solide|Le verre des vieilles fenêtres n'a pas coulé avec le temps : c'est un solide amorphe, et les irrégularités viennent de sa fabrication ancienne.
Science|La foudre plus chaude que le Soleil|Un éclair peut atteindre environ 30 000 degrés, soit plusieurs fois la température de la surface du Soleil.
Science|Le son va plus vite dans l'eau|Le son se propage environ quatre fois plus vite dans l'eau que dans l'air.
Science|Ton corps contient du fer|Le fer de ton sang suffirait à fabriquer un petit clou d'environ 5 centimètres.
Science|La glace flotte grâce à l'eau|L'eau est rare : en gelant, elle prend plus de place, ce qui fait flotter la glace et protège la vie des lacs en hiver.
Science|Un jour sur Vénus|Sur Vénus, une rotation complète dure plus longtemps qu'une année vénusienne.
Science|Les étoiles en plein jour|Depuis le fond d'un puits, on ne voit pas les étoiles en plein jour : c'est une légende, le ciel reste trop lumineux.
Animaux|Le cœur de la baleine bleue|Le cœur d'une baleine bleue pèse environ 180 kilos et ses battements peuvent être détectés à plusieurs kilomètres.
Animaux|La pieuvre a trois cœurs|La pieuvre possède trois cœurs et du sang bleu, car il transporte l'oxygène grâce au cuivre plutôt qu'au fer.
Animaux|Les vaches ont des amies|Les vaches forment des liens privilégiés avec certaines congénères et sont plus calmes en leur présence.
Animaux|Le paresseux nage bien|Le paresseux, lent sur terre, nage environ trois fois plus vite qu'il ne se déplace au sol.
Animaux|Les flamants roses naissent gris|Les flamants roses naissent gris : leur couleur vient des pigments des algues et petits crustacés qu'ils mangent.
Animaux|La loutre tient la main|Les loutres de mer se tiennent parfois par la patte en dormant pour ne pas dériver loin les unes des autres.
Animaux|Le guépard ne rugit pas|Le guépard ne rugit pas : il ronronne, miaule et émet des petits cris aigus.
Animaux|Les abeilles dansent|Les abeilles indiquent la direction et la distance des fleurs à leurs sœurs par une danse en huit.
Animaux|Le requin plus vieux que l'arbre|Les requins existent depuis plus de 400 millions d'années, avant l'apparition des premiers arbres.
Animaux|Le wombat fait des cubes|Les crottes du wombat sont cubiques, ce qui les empêche de rouler et marque mieux son territoire.
Espace|Des empreintes éternelles|Sur la Lune, sans vent ni pluie, les empreintes des astronautes peuvent rester des millions d'années.
Espace|Saturne flotterait|Saturne est la planète la moins dense du Système solaire : elle flotterait dans un océan assez grand.
Espace|Le Soleil contient presque tout|Le Soleil représente environ 99,86 pour cent de la masse du Système solaire.
Espace|Une cuillère d'étoile à neutrons|Une cuillère à café de matière d'étoile à neutrons pèserait des milliards de tonnes.
Espace|Jupiter protège la Terre|La gravité de Jupiter dévie ou capture une partie des comètes et astéroïdes qui pourraient menacer la Terre.
Espace|La lumière du Soleil est vieille|La lumière du Soleil met environ 8 minutes et 20 secondes à nous parvenir.
Espace|Il pleut du métal sur Vénus|Sur Vénus, la chaleur vaporise certains métaux qui retombent en neige métallique sur les sommets.
Espace|La Lune s'éloigne|La Lune s'éloigne de la Terre d'environ 3,8 centimètres par an.
Espace|Mars a le plus grand volcan|Olympus Mons, sur Mars, est le plus grand volcan connu du Système solaire : environ 22 kilomètres de haut.
Espace|Des étoiles plus nombreuses que les grains de sable|On estime le nombre d'étoiles dans l'univers observable à bien plus que le nombre de grains de sable sur toutes les plages de la Terre.
Corps humain|Ton nez retient 50 000 odeurs|Le nez humain peut distinguer des milliers d'odeurs, bien plus qu'on ne l'a longtemps cru.
Corps humain|Les os plus résistants que l'acier|À poids égal, l'os est plus résistant que l'acier, tout en restant léger et vivant.
Corps humain|Tu perds des cellules chaque jour|Ton corps perd environ 30 000 à 40 000 cellules de peau chaque minute.
Corps humain|Le cerveau consomme beaucoup|Le cerveau ne pèse qu'environ 2 pour cent du corps mais consomme près de 20 pour cent de son énergie au repos.
Corps humain|Tes empreintes sont uniques|Même les vrais jumeaux n'ont pas exactement les mêmes empreintes digitales.
Corps humain|Le cœur bat 100 000 fois par jour|Un cœur humain bat en moyenne environ 100 000 fois par jour, soit plus de 3 milliards de fois dans une vie.
Corps humain|Tu grandis la nuit|Tu es légèrement plus grand le matin : la colonne vertébrale se détend pendant le sommeil.
Corps humain|La langue a une empreinte|Comme les doigts, la langue de chacun possède un motif unique.
Corps humain|Les yeux clignent 15 000 fois|On cligne des yeux environ 15 000 à 20 000 fois par jour, ce qui humidifie et protège l'œil.
Corps humain|Un éternuement très rapide|L'air expulsé lors d'un éternuement peut dépasser 150 kilomètres par heure.
Géographie|La Russie sur 11 fuseaux|La Russie s'étend sur 11 fuseaux horaires, plus que tout autre pays.
Géographie|Le Sahara n'est pas le plus grand désert|Le plus grand désert du monde est l'Antarctique : un désert se définit par le manque de précipitations, pas par la chaleur.
Géographie|Un lac plus grand que des mers|La mer Caspienne est en réalité le plus grand lac du monde.
Géographie|Le Nil et l'Amazone|Le Nil est généralement considéré comme le plus long fleuve, environ 6 650 kilomètres, juste devant l'Amazone selon les mesures.
Géographie|Une ville sur deux continents|Istanbul s'étend à la fois en Europe et en Asie, séparées par le détroit du Bosphore.
Géographie|Le point le plus bas|La mer Morte, à environ 430 mètres sous le niveau de la mer, est le point terrestre le plus bas.
Géographie|Des pays sans fleuve|L'Arabie saoudite est le plus grand pays sans aucun fleuve permanent.
Géographie|La France et ses mers|La France métropolitaine est bordée par la Manche, l'océan Atlantique et la mer Méditerranée.
Géographie|Un volcan en France|La chaîne des Puys, en Auvergne, compte environ 80 volcans, dont le puy de Dôme.
Géographie|Le désert d'Atacama|Le désert d'Atacama, au Chili, est l'un des endroits les plus secs de la planète : certaines zones n'ont pas vu de pluie pendant des années.
Art & culture|La Joconde sans sourcils|La Joconde semble sans sourcils ni cils : la mode de l'époque les épilait, et le temps a aussi effacé des détails fins.
Art & culture|Van Gogh presque inconnu|Vincent van Gogh n'a vendu qu'un nombre très limité de tableaux de son vivant et n'est devenu célèbre qu'après sa mort.
Art & culture|Le premier roman|Le Dit du Genji, écrit au Japon vers l'an 1000 par Murasaki Shikibu, est souvent considéré comme le premier roman moderne.
Art & culture|Shakespeare invente des mots|On attribue à Shakespeare l'invention ou la popularisation de plus de 1 700 mots anglais.
Art & culture|La statue de la Liberté était cuivre|À son inauguration en 1886, la statue de la Liberté était couleur cuivre brillant ; l'oxydation l'a rendue verte en une vingtaine d'années.
Art & culture|Le Louvre était une forteresse|Le musée du Louvre a d'abord été une forteresse médiévale construite à la fin du XIIe siècle.
Art & culture|Beethoven sourd|Beethoven a composé certaines de ses plus grandes œuvres alors qu'il était devenu presque totalement sourd.
Art & culture|Le cinéma a 130 ans|La première projection publique payante des frères Lumière a eu lieu à Paris le 28 décembre 1895.
Art & culture|Un livre en un seul mot|Certains livres jouent avec la contrainte : La Disparition de Georges Perec, en 1969, est écrit sans la lettre e.
Art & culture|La tour de Pise penche depuis sa construction|La tour de Pise a commencé à pencher dès sa construction au XIIe siècle, à cause d'un sol trop meuble.
Sport|Le marathon et ses 42 kilomètres|La distance du marathon, 42,195 kilomètres, a été fixée aux Jeux olympiques de Londres en 1908 pour que l'arrivée se fasse devant la loge royale.
Sport|Les Jeux olympiques antiques|Les Jeux olympiques antiques, en Grèce, ne comptaient au début qu'une seule épreuve : une course de stade d'environ 192 mètres.
Sport|Le premier ballon de foot|Les premiers ballons de football étaient des vessies de porc gonflées, à la forme irrégulière.
Sport|Une partie d'échecs très longue|La plus longue partie d'échecs de tournoi a duré plus de 20 heures et 269 coups, en 1989.
Sport|Le tennis et le zéro|Au tennis, zéro se dit love en anglais, probablement déformation du français l'œuf, pour la forme du zéro.
Sport|Le Tour de France de 1903|Le premier Tour de France, en 1903, comptait 6 étapes seulement, mais certaines dépassaient 400 kilomètres.
Sport|La ceinture noire n'est pas la fin|Dans les arts martiaux japonais, la ceinture noire marque le début de la maîtrise, pas sa fin : il existe ensuite des degrés appelés dan.
Sport|Un record de vitesse humain|Usain Bolt a atteint environ 44,7 kilomètres par heure lors de son record du monde du 100 mètres en 2009.
Sport|Le golf sur la Lune|En 1971, l'astronaute Alan Shepard a frappé des balles de golf sur la Lune.
Sport|Les anneaux olympiques|Les cinq anneaux olympiques représentent les continents habités, et leurs couleurs se retrouvent dans presque tous les drapeaux.
Inventions|L'erreur du Post-it|La colle du Post-it vient d'une recherche ratée d'une colle forte : trop faible, elle est devenue parfaite pour des notes repositionnables.
Inventions|Le micro-ondes et le chocolat|Percy Spencer a eu l'idée du micro-ondes après qu'une barre chocolatée a fondu dans sa poche près d'un radar.
Inventions|La pénicilline par hasard|Alexander Fleming a découvert la pénicilline en 1928 grâce à une moisissure tombée par hasard sur ses cultures.
Inventions|Le velcro et les chardons|Le velcro a été inventé après l'observation de graines de bardane accrochées aux vêtements et au chien de son inventeur.
Inventions|Internet n'a pas d'inventeur unique|Le Web a été inventé par Tim Berners-Lee en 1989 au CERN, mais Internet repose sur des travaux de nombreux chercheurs depuis les années 1960.
Inventions|La première souris en bois|La première souris d'ordinateur, présentée en 1968, était une boîte en bois avec deux roulettes.
Inventions|Le papier toilette tardif|Le papier toilette en rouleau n'est devenu courant qu'à la fin du XIXe siècle.
Inventions|Les essuie-glaces par une femme|Les essuie-glaces ont été inventés en 1903 par Mary Anderson, qui avait remarqué les conducteurs obligés de s'arrêter sous la neige.
Inventions|Le GPS et la relativité|Le GPS doit corriger les effets de la relativité d'Einstein, sinon il dériverait d'environ 10 kilomètres par jour.
Inventions|La dynamite et le prix Nobel|Alfred Nobel, inventeur de la dynamite, a créé les prix Nobel pour récompenser ceux qui servent l'humanité.
Mer|L'océan le plus profond|La fosse des Mariannes descend à près de 11 000 mètres : l'Everest y tiendrait entièrement sous l'eau.
Mer|Des vagues scélérates|Les vagues scélérates, deux fois plus hautes que leurs voisines, ont longtemps été prises pour des légendes de marins avant d'être mesurées.
Mer|Le corail est un animal|Les coraux sont des animaux, proches des méduses, qui construisent des squelettes de calcaire en colonies.
Mer|Une méduse presque immortelle|Une petite méduse, Turritopsis dohrnii, peut revenir à un stade juvénile après l'âge adulte, ce qui la rend biologiquement quasi immortelle.
Mer|Le sel des océans|Si on séchait tous les océans, le sel formerait une couche d'environ 150 mètres sur les continents.
Mer|Des rivières sous la mer|Dans certaines grottes sous-marines, de l'eau plus dense forme de véritables rivières et lacs au fond de l'océan.
Mer|Le chant des baleines|Les chants des baleines à bosse évoluent d'année en année, comme des modes musicales partagées par tout un océan.
Mer|La bioluminescence|La plupart des animaux des grandes profondeurs produisent leur propre lumière : c'est la bioluminescence.
Mer|Un poisson qui marche|Le périophthalme est un poisson qui se déplace sur la vase à l'aide de ses nageoires, hors de l'eau.
Mer|Les marées et la Lune|Les marées sont principalement causées par l'attraction de la Lune sur les océans.
Langue|Le mot le plus long|Le nom chimique complet de la titine, une protéine, compte plus de 189 000 lettres : c'est le mot le plus long jamais écrit.
Langue|Des mots sans voyelle|En français, certains mots n'ont pas de voyelle écrite, comme le mot rythmique qui utilise y comme voyelle.
Langue|Le point d'interrogation|Le point d'interrogation viendrait de l'abréviation latine de quaestio, question, réduite à qo puis transformée en signe.
Langue|Plus de 7 000 langues|On parle environ 7 000 langues dans le monde, et une disparaît en moyenne toutes les deux semaines.
Langue|Le français et le nombre de lettres|La phrase Portez ce vieux whisky au juge blond qui fume contient toutes les lettres de l'alphabet : c'est un pangramme.
Langue|Des couleurs sans nom|Certaines langues n'ont que deux mots de couleur, pour le clair et le sombre, et distinguent pourtant les nuances.
Langue|Le mot merci|Merci vient du latin merces, le salaire ou la récompense, avant de devenir une formule de politesse.
Langue|L'alphabet le plus court|La langue rotokas, en Papouasie-Nouvelle-Guinée, n'utilise que 12 lettres.
Langue|Des palindromes célèbres|Ésope reste ici et se repose est un palindrome français : il se lit dans les deux sens, accents et espaces mis à part.
Langue|Le signe arobase|Le symbole @ servait déjà chez les marchands du XVIe siècle pour indiquer un prix unitaire, bien avant les e-mails.
Insolite|Les chaussettes perdues|Une étude britannique a estimé qu'une personne perd en moyenne plus de 1 000 chaussettes au cours de sa vie.
Insolite|Le plastique des billets|Certains pays impriment leurs billets sur un polymère plastique presque indéchirable et lavable.
Insolite|Un hôtel de glace|Chaque hiver, en Suède, un hôtel entièrement fait de glace et de neige est reconstruit, puis fond au printemps.
Insolite|Le plus vieil arbre|Un pin de Californie, surnommé Mathusalem, a plus de 4 800 ans : il germait avant les pyramides de Gizeh.
Insolite|Des pluies de poissons|Des pluies de poissons ou de grenouilles se produisent réellement quand des trombes aspirent des animaux puis les relâchent plus loin.
Insolite|Le silence assourdissant|Dans la chambre la plus silencieuse du monde, à Minneapolis, on entend son propre sang circuler ; personne n'y reste longtemps.
Insolite|Un village sous un toit|Le village de Whittier, en Alaska, loge presque tous ses habitants dans un seul grand bâtiment.
Insolite|La bibliothèque de sable|En Mauritanie, Chinguetti conserve des manuscrits médiévaux dans des bibliothèques familiales au milieu du désert.
Insolite|Des chats maires|Plusieurs villages ont élu symboliquement un chat ou un chien comme maire honoraire.
Insolite|Le temps d'un clin d'œil|Un clin d'œil dure environ un tiers de seconde, et on passe plusieurs jours de sa vie les yeux fermés à cligner.
Histoire|Le premier feu rouge|Le premier feu de circulation électrique a été installé en 1914 à Cleveland, aux États-Unis, avec seulement le rouge et le vert.
Histoire|La monnaie en coquillages|Pendant des siècles, des coquillages appelés cauris ont servi de monnaie dans une grande partie de l'Afrique et de l'Asie.
Science|Les arbres communiquent|Les arbres échangent des signaux et des nutriments par un réseau souterrain de champignons relié à leurs racines.
Science|Le point le plus froid du laboratoire|En laboratoire, on a refroidi de la matière à une fraction de degré au-dessus du zéro absolu, bien plus froid que l'espace interstellaire.
Animaux|Le cœur d'une crevette|Le cœur d'une crevette se trouve dans sa tête, juste derrière ses yeux.
Animaux|Les loutres se tiennent la patte|Les loutres de mer dorment souvent en se tenant par la patte pour ne pas dériver loin les unes des autres.
Espace|Des empreintes presque éternelles|Sans vent ni pluie, les empreintes laissées sur la Lune peuvent rester visibles pendant des millions d'années.
Espace|La Lune s'éloigne chaque année|La Lune s'éloigne de la Terre d'environ 3,8 centimètres par an, mesurés grâce à des réflecteurs posés par les astronautes.
Corps humain|Ton nez se souvient|Le nez humain peut distinguer plus d'un billion d'odeurs différentes selon les estimations des chercheurs.
Corps humain|Des os plus légers que l'acier|À poids égal, l'os est plus résistant que l'acier, tout en restant léger grâce à sa structure interne en nid d'abeille.
Géographie|Un désert dans l'océan|Le désert d'Atacama, au Chili, est si sec que certaines stations météo n'y ont jamais enregistré de pluie pendant des années.
Géographie|La Russie compte 11 fuseaux|La Russie s'étend sur onze fuseaux horaires, plus que n'importe quel autre pays d'un seul tenant.
Art & culture|Le sourire de la Joconde|La Joconde est peinte sur un panneau de bois de peuplier, et non sur une toile.
Art & culture|Un musée sous la pyramide|La pyramide du Louvre, inaugurée en 1989, sert d'entrée principale au musée le plus visité du monde.
Sport|Le marathon et sa légende|La distance du marathon, 42,195 kilomètres, a été fixée aux Jeux olympiques de Londres en 1908.
Sport|Des médailles en or massif|Les médailles d'or olympiques ne sont plus en or massif depuis 1912 : elles sont surtout en argent recouvert d'or.
Inventions|Le Velcro inspiré des chardons|Le Velcro a été inventé après qu'un ingénieur suisse a observé des graines de bardane accrochées aux poils de son chien.
Inventions|La carte à puce est française|La carte à puce a été brevetée en 1974 par l'inventeur français Roland Moreno.
Mer|La fosse des Mariannes|La fosse des Mariannes descend à près de 11 kilomètres sous la surface du Pacifique.
Mer|Des vagues de lumière|Certaines nuits, le plancton bioluminescent fait briller les vagues en bleu quand on remue l'eau.
Langue|Un mot pour chaque neige|Plusieurs langues du Grand Nord possèdent de nombreux mots différents pour décrire les états de la neige et de la glace.
Langue|Le point d'interrogation espagnol|En espagnol, les questions commencent par un point d'interrogation renversé : ¿.
Insolite|Des chèvres dans les arbres|Au Maroc, des chèvres grimpent dans les arganiers pour manger leurs fruits.
Insolite|Un hôtel de glace refait chaque année|L'hôtel de glace de Jukkasjärvi, en Suède, est reconstruit chaque hiver avec la glace de la rivière Torne.
Musique|Le piano compte 88 touches|Un piano moderne possède 88 touches : 52 blanches et 36 noires.
Musique|La plus longue chanson du monde|Certaines œuvres expérimentales sont prévues pour durer des années, jouées par un orgue qui change de note très lentement.
Musique|Beethoven composait sourd|Beethoven a composé certaines de ses œuvres les plus célèbres alors qu'il avait presque complètement perdu l'audition.
Musique|Le violon et ses cordes|Les cordes d'un violon étaient autrefois fabriquées en boyau de mouton, d'où le nom de « cordes en boyau ».
Musique|Un orchestre sous l'eau|Le son voyage environ quatre fois plus vite dans l'eau que dans l'air, ce qui change complètement la perception d'une musique immergée.
Musique|La note la plus grave|L'orgue de certaines cathédrales peut produire des notes si graves qu'on les ressent plus qu'on ne les entend.
Musique|Mozart enfant prodige|Mozart a composé ses premières pièces vers l'âge de cinq ans et tournait déjà en Europe enfant.
Musique|Le disque vinyle revient|Après des années de déclin, les ventes de disques vinyle ont dépassé celles des CD dans plusieurs pays.
Cinéma|Le premier film durait moins d'une minute|Le premier film projeté en public par les frères Lumière, en 1895, montrait des ouvriers sortant d'une usine pendant moins d'une minute.
Cinéma|Un film tourné en un seul plan|Certains films célèbres sont montés pour donner l'illusion d'un seul plan continu du début à la fin.
Cinéma|La voix de Dark Vador|La respiration de Dark Vador a été créée en enregistrant un plongeur respirant dans un détendeur.
Cinéma|Des décors en miniature|Avant les images de synthèse, les explosions de vaisseaux spatiaux étaient souvent filmées avec des maquettes miniatures.
Cinéma|Le plus long générique|Certains génériques de fin durent plus de dix minutes tant les équipes de tournage sont nombreuses.
Cinéma|Le cinéma muet n'était pas silencieux|À l'époque du muet, un pianiste ou un orchestre accompagnait presque toujours la projection en salle.
Cinéma|Une claque de clap|Le clap sert à synchroniser l'image et le son : le bruit sec permet de les aligner au montage.
Cinéma|Des affiches peintes à la main|Jusque dans les années 1980, la plupart des affiches de cinéma étaient peintes à la main par des illustrateurs.
Nourriture|Le croissant vient de Vienne|Le croissant est né à Vienne, en Autriche, avant d'être adopté et perfectionné par les boulangers parisiens.
Nourriture|La pomme de terre venue des Andes|La pomme de terre a été domestiquée dans les Andes il y a plusieurs milliers d'années, avec des milliers de variétés.
Nourriture|Le chocolat était une boisson|Chez les Mayas et les Aztèques, le cacao se buvait amer et épicé, parfois avec du piment.
Nourriture|Un fromage plus vieux que Rome|Des traces de fabrication de fromage vieilles d'environ 7 000 ans ont été retrouvées en Europe.
Nourriture|La vanille et son orchidée|La vanille vient d'une orchidée dont chaque fleur doit souvent être pollinisée à la main pour donner une gousse.
Nourriture|Le miel des abeilles voyageuses|Pour produire un kilo de miel, les abeilles d'une ruche parcourent ensemble l'équivalent de plusieurs tours du monde.
Nourriture|La carotte n'était pas orange|Les premières carottes cultivées étaient violettes ou jaunes ; la carotte orange a été sélectionnée aux Pays-Bas.
Nourriture|Le sel, ancienne monnaie|Le mot « salaire » vient du latin salarium, lié au sel, denrée précieuse dans l'Antiquité.
Technologie|Le premier bug informatique|En 1947, un papillon de nuit coincé dans un ordinateur a été collé dans le journal de bord : un vrai insecte, un « bug ».
Technologie|Internet a commencé petit|Le réseau ancêtre d'Internet reliait au départ seulement quatre universités américaines, en 1969.
Technologie|Le premier SMS|Le premier SMS, envoyé en 1992, disait simplement « Merry Christmas ».
Technologie|Une disquette plus légère qu'un souffle|Les premières disquettes pouvaient contenir seulement quelques dizaines de kilooctets, moins qu'une seule photo actuelle.
Technologie|Le GPS et ses horloges|Les satellites GPS embarquent des horloges atomiques si précises qu'il faut corriger les effets de la relativité.
Technologie|Le clavier QWERTY|La disposition QWERTY a été pensée au XIXe siècle pour éviter que les tiges des machines à écrire ne se coincent.
Technologie|Des câbles sous les océans|Presque tout le trafic Internet intercontinental passe par des câbles posés au fond des océans.
Technologie|Le premier site web existe toujours|Le tout premier site web, mis en ligne en 1991 au CERN, est encore consultable aujourd'hui.
Nature|Un arbre vieux de 5 000 ans|Certains pins des montagnes Blanches, en Californie, ont près de 5 000 ans et sont parmi les plus vieux êtres vivants.
Nature|La forêt qui respire|Une grande forêt libère chaque jour d'énormes quantités de vapeur d'eau, au point de créer ses propres nuages.
Nature|Des champignons géants|Un champignon souterrain de l'Oregon s'étend sur plusieurs kilomètres carrés : c'est un seul organisme.
Nature|La foudre crée du verre|Quand la foudre frappe du sable, elle peut le fondre en tubes de verre appelés fulgurites.
Nature|Des rivières dans le ciel|Des fleuves de vapeur d'eau invisibles, les rivières atmosphériques, transportent plus d'eau que l'Amazone.
Nature|Le plus grand être vivant|Le plus grand organisme connu est un champignon ; le plus grand animal reste la baleine bleue.
Nature|Des graines qui attendent des siècles|Des graines de lotus vieilles de plus de mille ans ont réussi à germer après avoir dormi dans la vase.
Nature|La neige n'est pas blanche|Un flocon de neige est en réalité transparent ; c'est la lumière diffusée par la glace qui le fait paraître blanc.
Transports|Le premier métro à vapeur|Le premier métro de Londres, en 1863, fonctionnait avec des locomotives à vapeur dans des tunnels enfumés.
Transports|Un train qui lévite|Les trains à sustentation magnétique flottent au-dessus de leur rail grâce à des aimants, sans frottement.
Transports|Le vélo plus efficace que la marche|À énergie égale, le vélo est l'un des moyens de transport les plus efficaces jamais inventés.
Transports|Des bateaux dans le désert|En Mauritanie, un train de minerai de fer de plus de deux kilomètres traverse le Sahara.
Transports|Le premier vol en ballon|En 1783, le premier vol habité en montgolfière a eu lieu à Paris, devant le roi Louis XVI.
Transports|Une route qui chante|Certaines routes possèdent des rainures qui font jouer une mélodie aux pneus quand on roule à la bonne vitesse.
Transports|Le phare le plus ancien encore en service|Le phare d'Hercule, en Espagne, construit par les Romains, guide encore les navires aujourd'hui.
Transports|Des avions en papier record|Le record de vol d'un avion en papier dépasse les 60 mètres, plus que la longueur d'un terrain de basket.
"""

data class Anecdote(val category: String, val title: String, val detail: String, val mine: Boolean = false)

val BUILTIN_ANECDOTES: List<Anecdote> = ANECDOTE_DATA.trim().lines().mapNotNull { line ->
    val parts = line.split("|", limit = 3)
    if (parts.size == 3) Anecdote(parts[0], parts[1], parts[2]) else null
}
val PERSONAL_CATEGORIES = listOf("Anecdote", "Histoire drôle", "Mystère", "Horreur", "Découverte")

class MainActivity : LeafBase() {
    override val prefsName = "leafanecdote_local"
    override val appTitle = "LeafAnecdote"
    override val versionLabel = "version 0.3.0"
    override val defaultAccent = Color.rgb(244, 114, 182)

    private var filter = "Tout"
    private var query = ""
    private var quizScore = 0
    private var quizTotal = 0
    private var quizStreak = 0
    private var sortMode = "Bibliothèque"
    private var shownCount = 30

    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); showHome() }

    // Ancien format relu exactement : entries = [{category,title,detail}]
    private fun myEntries(): MutableList<Anecdote> {
        val array = jsonArrayPref("entries")
        return (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            Anecdote(o.optString("category", "Anecdote"), o.optString("title"), o.optString("detail"), mine = true)
        }.filter { it.title.isNotBlank() }.toMutableList()
    }

    private fun saveMyEntries(list: List<Anecdote>) {
        val array = JSONArray()
        list.forEach { array.put(JSONObject().put("category", it.category).put("title", it.title).put("detail", it.detail)) }
        saveJsonArrayPref("entries", array)
    }

    private fun favorites(): MutableSet<String> = stringListPref("favorites_v2").toMutableSet()
    private fun recents(): MutableList<String> = stringListPref("recents_v2")
    private fun readLater(): MutableList<String> = stringListPref("read_later_v3")
    private fun readDone(): MutableSet<String> = stringListPref("read_done_v3").toMutableSet()

    private fun allAnecdotes(): List<Anecdote> = myEntries() + BUILTIN_ANECDOTES
    private fun categories(): List<String> =
        listOf("Tout", "⭐ Favoris", "📌 À lire", "✅ Déjà lues", "🕘 Récents", "✍ Mes récits") +
            (BUILTIN_ANECDOTES.map { it.category } + PERSONAL_CATEGORIES + myEntries().map { it.category }).distinct()

    private fun visible(): List<Anecdote> {
        val favs = favorites(); val rec = recents()
        var list = when (filter) {
            "Tout" -> allAnecdotes()
            "⭐ Favoris" -> allAnecdotes().filter { it.title in favs }
            "📌 À lire" -> readLater().mapNotNull { title -> allAnecdotes().firstOrNull { it.title == title } }
            "✅ Déjà lues" -> allAnecdotes().filter { it.title in readDone() }
            "🕘 Récents" -> rec.mapNotNull { title -> allAnecdotes().firstOrNull { it.title == title } }
            "✍ Mes récits" -> myEntries()
            else -> allAnecdotes().filter { it.category == filter }
        }
        if (query.isNotBlank()) {
            list = list.filter { matchesQuery(it.title + " " + it.detail + " " + it.category, query) }
        }
        return when (sortMode) {
            "A → Z" -> list.sortedBy { normalizeText(it.title) }
            "Par catégorie" -> list.sortedWith(compareBy({ normalizeText(it.category) }, { normalizeText(it.title) }))
            "Plus courtes" -> list.sortedBy { it.detail.length }
            "Plus longues" -> list.sortedByDescending { it.detail.length }
            "Pas encore lues" -> list.sortedBy { if (it.title in readDone()) 1 else 0 }
            else -> list
        }
    }

    private fun showHome() {
        backAction = null
        screen("Anecdotes, culture courte et tes propres récits — tout est visible dès l'entrée.") {
            val mine = myEntries()
            val dayIndex = (System.currentTimeMillis() / 86400000L).toInt()
            val ofDay = BUILTIN_ANECDOTES[((dayIndex % BUILTIN_ANECDOTES.size) + BUILTIN_ANECDOTES.size) % BUILTIN_ANECDOTES.size]
            addView(card {
                addView(tv("📅 Anecdote du jour · ${ofDay.category}", 13f, true, accent))
                addView(tv(ofDay.title, 19f, true))
                addView(tv(ofDay.detail, 15f))
                val row = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
                row.addView(btn("🎲 Au hasard", true) { openAnecdote(allAnecdotes().random()) })
                row.addView(btn("🧠 Quiz vrai / faux") { showQuiz() })
                row.addView(btn("✍ Écrire") { showEditor(null) })
                addView(row)
                val row2 = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
                row2.addView(btn("🗂 Quiz : devine la catégorie") { showCategoryQuiz() })
                val unread = BUILTIN_ANECDOTES.filter { it.title !in readDone() }
                row2.addView(btn("🌱 Une pas encore lue") {
                    openAnecdote(if (unread.isEmpty()) BUILTIN_ANECDOTES.random() else unread.random())
                })
                addView(row2)
            })
            val readCount = BUILTIN_ANECDOTES.count { it.title in readDone() }
            val pct = if (BUILTIN_ANECDOTES.isEmpty()) 0 else readCount * 100 / BUILTIN_ANECDOTES.size
            addView(card {
                addView(tv("📈 Ta progression : $readCount / ${BUILTIN_ANECDOTES.size} anecdotes lues ($pct %) · 📌 ${readLater().size} à lire · ⭐ ${favorites().size} favori(s)", 14f, true))
                addView(tv("■".repeat((pct / 5).coerceIn(0, 20)) + "□".repeat(20 - (pct / 5).coerceIn(0, 20)), 13f, false, accent))
                val best = prefs.getInt("quiz_best_streak", 0)
                if (best > 0) addView(tv("🧠 Meilleure série au quiz : $best bonne(s) réponse(s) d'affilée", 12f, false, muted))
            })
            addView(tv("${BUILTIN_ANECDOTES.size} anecdotes intégrées · ${mine.size} récit(s) à toi · ${favorites().size} favori(s) · ${categories().size - 6} catégories", 13f, true, accent))
            val search = input("🔎 Rechercher un mot, un thème, une anecdote…", query)
            addView(search)
            addView(chipRow(categories(), filter) { filter = it; shownCount = 30; showHome() })
            addView(tv("Trier par", 12f, true, accent))
            addView(chipRow(listOf("Bibliothèque", "A → Z", "Par catégorie", "Plus courtes", "Plus longues", "Pas encore lues"), sortMode) {
                sortMode = it; shownCount = 30; showHome()
            })
            val listBox = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL }
            addView(listBox)
            fun refresh() {
                listBox.removeAllViews()
                val items = visible()
                listBox.addView(tv("${items.size} résultat(s)" + if (filter != "Tout") " dans « $filter »" else "", 12f, false, muted))
                if (items.isEmpty()) listBox.addView(tv("Rien ici pour le moment. Écris ton premier récit avec le bouton ✍ Écrire, ou change de catégorie.", 14f, false, muted))
                items.take(shownCount).forEach { item -> listBox.addView(anecdoteCard(item)) }
                if (items.size > shownCount) {
                    listBox.addView(wideBtn("⬇ Afficher plus (${items.size - shownCount} restantes)", true) {
                        shownCount += 30; refresh()
                    })
                }
            }
            onTextChangedDebounced(search) { query = it; shownCount = 30; refresh() }
            refresh()
            section(this, "✍ MES RÉCITS & OUTILS")
            addView(card {
                addView(tv("Tes histoires restent sur ton téléphone, classées par type ou ta propre catégorie.", 14f))
                val row = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
                row.addView(btn("✍ Nouveau récit", true) { showEditor(null) })
                row.addView(btn("⬇ Exporter JSON") { exportJson("LeafAnecdote-sauvegarde.json", exportData()) })
                row.addView(btn("⬆ Importer JSON") { importJson { text -> importData(text) } })
                addView(row)
                addView(btn("📋 Copier la sauvegarde") { copyText(exportData()) })
                val myCats = myEntries().map { it.category }.distinct()
                if (myCats.isNotEmpty()) addView(wideBtn("🏷 Renommer une de mes catégories") {
                    choose("Catégorie à renommer", myCats) { old ->
                        prompt("Nouveau nom", "Nom de la catégorie", old) { newName ->
                            if (newName.isNotBlank() && newName != old) {
                                saveMyEntries(myEntries().map { if (it.category == old) it.copy(category = newName) else it })
                                toast("Catégorie « $old » renommée en « $newName »."); showHome()
                            }
                        }
                    }
                })
            })
            settingsBlock(this) { showHome() }
        }
    }

    private fun anecdoteCard(item: Anecdote): View = card {
        val fav = item.title in favorites()
        val badges = (if (fav) "  ⭐" else "") + (if (item.title in readLater()) "  📌" else "") +
            (if (item.title in readDone()) "  ✅ lue" else "")
        addView(tv((if (item.mine) "✍ " else "") + item.category + badges, 12f, true, accent))
        addView(tv(item.title, 17f, true))
        addView(tv(if (item.detail.length > 180) item.detail.take(180) + "…" else item.detail, 14f, false, muted))
        val row = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(btn("Lire", true) { openAnecdote(item) })
        row.addView(btn(if (fav) "⭐ Retirer" else "☆ Favori") { toggleFavorite(item.title); showHome() })
        row.addView(btn(if (item.title in readLater()) "📌 Retirer" else "📌 À lire") { toggleReadLater(item.title); showHome() })
        row.addView(btn("Partager") { shareText(item.title, item.title + "\n\n" + item.detail) })
        addView(row)
    }

    private fun toggleReadLater(title: String) {
        val list = readLater()
        if (title in list) list.remove(title) else list.add(0, title)
        saveStringListPref("read_later_v3", list.take(200))
    }

    private fun toggleFavorite(title: String) {
        val favs = favorites()
        if (title in favs) favs.remove(title) else favs.add(title)
        saveStringListPref("favorites_v2", favs.toList())
    }

    private fun openAnecdote(item: Anecdote) {
        val rec = recents(); rec.remove(item.title); rec.add(0, item.title)
        saveStringListPref("recents_v2", rec.take(30))
        val done = readDone(); done.add(item.title)
        saveStringListPref("read_done_v3", done.toList().take(1000))
        val later = readLater()
        if (item.title in later) { later.remove(item.title); saveStringListPref("read_later_v3", later) }
        backAction = { showHome() }
        screen(item.category + if (item.mine) " · ton récit" else " · culture courte") {
            addView(wideBtn("← Retour à la bibliothèque") { showHome() })
            addView(card {
                addView(tv(item.title, 24f, true))
                addView(tv(item.detail, 17f))
                addView(tv("${item.detail.split(Regex("\\s+")).count { it.isNotBlank() }} mots · lecture ${maxOf(1, item.detail.length / 900)} min", 12f, false, muted))
            })
            val row = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
            val fav = item.title in favorites()
            row.addView(btn(if (fav) "⭐ Favori" else "☆ Mettre en favori", true) { toggleFavorite(item.title); openAnecdote(item) })
            row.addView(btn("🎲 Une autre") { openAnecdote(allAnecdotes().random()) })
            row.addView(btn("Partager") { shareText(item.title, item.title + "\n\n" + item.detail) })
            row.addView(btn("Copier") { copyText(item.title + "\n\n" + item.detail) })
            addView(row)
            val siblings = allAnecdotes().filter { it.category == item.category }
            val pos = siblings.indexOfFirst { it.title == item.title }
            if (siblings.size > 1 && pos >= 0) {
                val nav = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
                nav.addView(btn("⬅ Précédente") { openAnecdote(siblings[(pos - 1 + siblings.size) % siblings.size]) })
                nav.addView(tv("${pos + 1} / ${siblings.size} dans ${item.category}", 12f, false, muted))
                nav.addView(btn("Suivante ➡") { openAnecdote(siblings[(pos + 1) % siblings.size]) })
                addView(nav)
            }
            if (item.mine) {
                val row2 = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
                row2.addView(btn("✎ Modifier") { showEditor(item) })
                row2.addView(btn("🗑 Supprimer") {
                    confirm("Supprimer ce récit ?", "« ${item.title} » sera retiré de ta bibliothèque locale.") {
                        saveMyEntries(myEntries().filter { it.title != item.title || it.detail != item.detail })
                        toast("Récit supprimé."); showHome()
                    }
                })
                addView(row2)
            }
            val same = BUILTIN_ANECDOTES.filter { it.category == item.category && it.title != item.title }.shuffled().take(3)
            if (same.isNotEmpty()) {
                section(this, "DANS LA MÊME CATÉGORIE")
                same.forEach { addView(anecdoteCard(it)) }
            }
        }
    }

    private fun showEditor(existing: Anecdote?) {
        backAction = { showHome() }
        var category = existing?.category ?: "Anecdote"
        screen(if (existing == null) "Écrire un récit" else "Modifier ton récit") {
            addView(wideBtn("← Retour") { showHome() })
            val catBox = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL }
            addView(tv("Type d'histoire", 13f, true, accent))
            addView(catBox)
            fun drawCats() {
                catBox.removeAllViews()
                val cats = (PERSONAL_CATEGORIES + myEntries().map { it.category }).distinct()
                catBox.addView(chipRow(cats + "＋ Ma catégorie", category) { picked ->
                    if (picked == "＋ Ma catégorie") prompt("Ta catégorie", "Ex. Voyage, Famille, Rêve…") { name ->
                        if (name.isNotBlank()) { category = name; drawCats() }
                    } else { category = picked; drawCats() }
                })
            }
            drawCats()
            val title = input("Titre de l'histoire", existing?.title ?: "")
            val detail = input("Ton récit…", existing?.detail ?: "", multi = true)
            addView(title); addView(detail)
            val counter = tv("", 12f, false, muted)
            fun updateCounter() {
                val text = detail.text.toString()
                counter.text = "${text.split(Regex("\\s+")).count { it.isNotBlank() }} mot(s) · ${text.length} caractère(s)"
            }
            onTextChanged(detail) { updateCounter() }
            updateCounter()
            addView(counter)
            addView(tv("Amorces si tu ne sais pas par où commencer :", 12f, true, accent))
            addView(chipRow(listOf("Ce jour-là…", "Personne ne le sait, mais…", "Tout a commencé quand…", "Le plus bizarre, c'est que…"), "") { starter ->
                val current = detail.text.toString()
                detail.setText(if (current.isBlank()) starter + " " else current + " " + starter + " ")
                detail.setSelection(detail.text.length)
            })
            addView(wideBtn("💾 Enregistrer l'histoire", true) {
                val t = title.text.toString().trim(); val d = detail.text.toString().trim()
                if (t.isBlank()) { toast("Ajoute d'abord un titre."); return@wideBtn }
                val list = myEntries()
                if (existing != null) list.removeAll { it.title == existing.title && it.detail == existing.detail }
                list.add(0, Anecdote(category, t, d, mine = true))
                saveMyEntries(list)
                toast("Élément enregistré dans « $category ».")
                filter = "✍ Mes récits"; showHome()
            })
        }
    }

    private fun showQuiz() {
        backAction = { showHome() }
        val item = BUILTIN_ANECDOTES.random()
        val truthful = (0..1).random() == 0
        val shown = if (truthful) item.detail else {
            val other = BUILTIN_ANECDOTES.filter { it.category == item.category && it.title != item.title }.randomOrNull()
            other?.detail ?: item.detail
        }
        val isTrue = shown == item.detail
        screen("Quiz vrai ou faux · score $quizScore / $quizTotal") {
            addView(wideBtn("← Retour") { showHome() })
            addView(card {
                addView(tv("🧠 ${item.category}", 13f, true, accent))
                addView(tv(item.title, 20f, true))
                addView(tv("« $shown »", 16f))
                addView(tv("Cette affirmation correspond-elle au titre ?", 13f, false, muted))
            })
            val answer = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL }
            addView(answer)
            fun reply(saidTrue: Boolean) {
                quizTotal++
                val good = saidTrue == isTrue
                if (good) { quizScore++; quizStreak++ } else quizStreak = 0
                if (quizStreak > prefs.getInt("quiz_best_streak", 0))
                    prefs.edit().putInt("quiz_best_streak", quizStreak).apply()
                answer.removeAllViews()
                answer.addView(card {
                    addView(tv(if (good) "✅ Bravo !" else "❌ Pas tout à fait.", 18f, true, accent))
                    addView(tv("La vraie anecdote : ${item.detail}", 15f))
                    addView(tv("Score : $quizScore / $quizTotal · série en cours : $quizStreak 🔥", 13f, true))
                })
                answer.addView(wideBtn("Question suivante", true) { showQuiz() })
                answer.addView(wideBtn("Lire l'anecdote en entier") { openAnecdote(item) })
            }
            val row = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(btn("✅ Vrai", true) { reply(true) })
            row.addView(btn("❌ Faux") { reply(false) })
            addView(row)
        }
    }

    private fun showCategoryQuiz() {
        backAction = { showHome() }
        val item = BUILTIN_ANECDOTES.random()
        val others = BUILTIN_ANECDOTES.map { it.category }.distinct().filter { it != item.category }.shuffled().take(2)
        val options = (others + item.category).shuffled()
        screen("Quiz : devine la catégorie · score $quizScore / $quizTotal") {
            addView(wideBtn("← Retour") { showHome() })
            addView(card {
                addView(tv(item.title, 20f, true))
                addView(tv(item.detail, 15f))
                addView(tv("Dans quelle catégorie ranger cette anecdote ?", 13f, false, muted))
            })
            val answer = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL }
            options.forEach { option ->
                addView(wideBtn(option) {
                    quizTotal++
                    val good = option == item.category
                    if (good) { quizScore++; quizStreak++ } else quizStreak = 0
                    if (quizStreak > prefs.getInt("quiz_best_streak", 0))
                        prefs.edit().putInt("quiz_best_streak", quizStreak).apply()
                    answer.removeAllViews()
                    answer.addView(card {
                        addView(tv(if (good) "✅ Bravo, c'est « ${item.category} » !" else "❌ C'était « ${item.category} ».", 16f, true, accent))
                        addView(tv("Score : $quizScore / $quizTotal · série : $quizStreak 🔥", 13f, true))
                    })
                    answer.addView(wideBtn("Question suivante", true) { showCategoryQuiz() })
                    answer.addView(wideBtn("Lire l'anecdote") { openAnecdote(item) })
                })
            }
            addView(answer)
        }
    }

    private fun exportData(): String {
        val root = JSONObject()
        root.put("app", "LeafAnecdote").put("version", 3)
        val array = JSONArray()
        myEntries().forEach { array.put(JSONObject().put("category", it.category).put("title", it.title).put("detail", it.detail)) }
        root.put("entries", array)
        root.put("favorites", JSONArray(favorites().toList()))
        root.put("recents", JSONArray(recents()))
        root.put("read_later", JSONArray(readLater()))
        root.put("read_done", JSONArray(readDone().toList()))
        root.put("quiz_best_streak", prefs.getInt("quiz_best_streak", 0))
        return root.toString(2)
    }

    private fun importData(text: String) {
        try {
            val trimmed = text.trim()
            val entriesArray: JSONArray
            var favs: JSONArray? = null
            var later: JSONArray? = null
            var done: JSONArray? = null
            var bestStreak = 0
            if (trimmed.startsWith("[")) {
                entriesArray = JSONArray(trimmed) // ancien format brut accepté
            } else {
                val root = JSONObject(trimmed)
                entriesArray = root.optJSONArray("entries") ?: JSONArray()
                favs = root.optJSONArray("favorites")
                later = root.optJSONArray("read_later")
                done = root.optJSONArray("read_done")
                bestStreak = root.optInt("quiz_best_streak", 0)
            }
            val list = myEntries()
            var added = 0
            for (i in 0 until entriesArray.length()) {
                val o = entriesArray.optJSONObject(i) ?: continue
                val title = o.optString("title"); if (title.isBlank()) continue
                if (list.none { it.title == title && it.detail == o.optString("detail") }) {
                    list.add(Anecdote(o.optString("category", "Anecdote"), title, o.optString("detail"), mine = true)); added++
                }
            }
            saveMyEntries(list)
            if (favs != null) {
                val merged = favorites()
                for (i in 0 until favs.length()) merged.add(favs.optString(i))
                saveStringListPref("favorites_v2", merged.toList())
            }
            if (later != null) {
                val merged = readLater()
                for (i in 0 until later.length()) { val t = later.optString(i); if (t.isNotBlank() && t !in merged) merged.add(t) }
                saveStringListPref("read_later_v3", merged.take(200))
            }
            if (done != null) {
                val merged = readDone()
                for (i in 0 until done.length()) merged.add(done.optString(i))
                saveStringListPref("read_done_v3", merged.filter { it.isNotBlank() }.take(1000))
            }
            if (bestStreak > prefs.getInt("quiz_best_streak", 0))
                prefs.edit().putInt("quiz_best_streak", bestStreak).apply()
            toast("$added récit(s) importé(s), sans écraser les tiens.")
            showHome()
        } catch (_: Exception) { toast("Fichier JSON non reconnu pour LeafAnecdote.") }
    }
}
