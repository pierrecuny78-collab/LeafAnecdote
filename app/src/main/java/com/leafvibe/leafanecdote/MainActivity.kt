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
            setPadding(dp(16), dp(12), dp(16), dp(12))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, dp(5), 0, dp(5)) }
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
    override val versionLabel = "version 0.2.0"
    override val defaultAccent = Color.rgb(244, 114, 182)

    private var filter = "Tout"
    private var query = ""
    private var quizScore = 0
    private var quizTotal = 0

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

    private fun allAnecdotes(): List<Anecdote> = myEntries() + BUILTIN_ANECDOTES
    private fun categories(): List<String> =
        listOf("Tout", "⭐ Favoris", "🕘 Récents", "✍ Mes récits") +
            (BUILTIN_ANECDOTES.map { it.category } + PERSONAL_CATEGORIES + myEntries().map { it.category }).distinct()

    private fun visible(): List<Anecdote> {
        val favs = favorites(); val rec = recents()
        var list = when (filter) {
            "Tout" -> allAnecdotes()
            "⭐ Favoris" -> allAnecdotes().filter { it.title in favs }
            "🕘 Récents" -> rec.mapNotNull { title -> allAnecdotes().firstOrNull { it.title == title } }
            "✍ Mes récits" -> myEntries()
            else -> allAnecdotes().filter { it.category == filter }
        }
        if (query.isNotBlank()) {
            val q = query.lowercase(Locale.FRANCE)
            list = list.filter { (it.title + " " + it.detail + " " + it.category).lowercase(Locale.FRANCE).contains(q) }
        }
        return list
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
            })
            addView(tv("${BUILTIN_ANECDOTES.size} anecdotes intégrées · ${mine.size} récit(s) à toi · ${favorites().size} favori(s) · ${categories().size - 4} catégories", 13f, true, accent))
            val search = input("🔎 Rechercher un mot, un thème, une anecdote…", query)
            addView(search)
            addView(chipRow(categories(), filter) { filter = it; showHome() })
            val listBox = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL }
            addView(listBox)
            fun refresh() {
                listBox.removeAllViews()
                val items = visible()
                listBox.addView(tv("${items.size} résultat(s)" + if (filter != "Tout") " dans « $filter »" else "", 12f, false, muted))
                if (items.isEmpty()) listBox.addView(tv("Rien ici pour le moment. Écris ton premier récit avec le bouton ✍ Écrire, ou change de catégorie.", 14f, false, muted))
                items.take(80).forEach { item -> listBox.addView(anecdoteCard(item)) }
                if (items.size > 80) listBox.addView(tv("… et ${items.size - 80} autres : affine avec la recherche ou une catégorie.", 12f, false, muted))
            }
            onTextChanged(search) { query = it; refresh() }
            refresh()
            section(this, "✍ MES RÉCITS & OUTILS")
            addView(card {
                addView(tv("Tes histoires restent sur ton téléphone, classées par type : ${PERSONAL_CATEGORIES.joinToString(", ")} — ou ta propre catégorie.", 14f))
                val row = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
                row.addView(btn("✍ Nouveau récit", true) { showEditor(null) })
                row.addView(btn("⬇ Exporter JSON") { exportJson("LeafAnecdote-sauvegarde.json", exportData()) })
                row.addView(btn("⬆ Importer JSON") { importJson { text -> importData(text) } })
                addView(row)
                addView(btn("📋 Copier la sauvegarde") { copyText(exportData()) })
            })
            settingsBlock(this) { showHome() }
        }
    }

    private fun anecdoteCard(item: Anecdote): View = card {
        val fav = item.title in favorites()
        addView(tv((if (item.mine) "✍ " else "") + item.category + if (fav) "  ⭐" else "", 12f, true, accent))
        addView(tv(item.title, 17f, true))
        addView(tv(if (item.detail.length > 180) item.detail.take(180) + "…" else item.detail, 14f, false, muted))
        val row = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(btn("Lire", true) { openAnecdote(item) })
        row.addView(btn(if (fav) "⭐ Retirer" else "☆ Favori") { toggleFavorite(item.title); showHome() })
        row.addView(btn("Partager") { shareText(item.title, item.title + "\n\n" + item.detail) })
        addView(row)
    }

    private fun toggleFavorite(title: String) {
        val favs = favorites()
        if (title in favs) favs.remove(title) else favs.add(title)
        saveStringListPref("favorites_v2", favs.toList())
    }

    private fun openAnecdote(item: Anecdote) {
        val rec = recents(); rec.remove(item.title); rec.add(0, item.title)
        saveStringListPref("recents_v2", rec.take(30))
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
                if (good) quizScore++
                answer.removeAllViews()
                answer.addView(card {
                    addView(tv(if (good) "✅ Bravo !" else "❌ Pas tout à fait.", 18f, true, accent))
                    addView(tv("La vraie anecdote : ${item.detail}", 15f))
                    addView(tv("Score : $quizScore / $quizTotal", 13f, true))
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

    private fun exportData(): String {
        val root = JSONObject()
        root.put("app", "LeafAnecdote").put("version", 2)
        val array = JSONArray()
        myEntries().forEach { array.put(JSONObject().put("category", it.category).put("title", it.title).put("detail", it.detail)) }
        root.put("entries", array)
        root.put("favorites", JSONArray(favorites().toList()))
        root.put("recents", JSONArray(recents()))
        return root.toString(2)
    }

    private fun importData(text: String) {
        try {
            val trimmed = text.trim()
            val entriesArray: JSONArray
            var favs: JSONArray? = null
            if (trimmed.startsWith("[")) {
                entriesArray = JSONArray(trimmed) // ancien format brut accepté
            } else {
                val root = JSONObject(trimmed)
                entriesArray = root.optJSONArray("entries") ?: JSONArray()
                favs = root.optJSONArray("favorites")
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
            toast("$added récit(s) importé(s), sans écraser les tiens.")
            showHome()
        } catch (_: Exception) { toast("Fichier JSON non reconnu pour LeafAnecdote.") }
    }
}
