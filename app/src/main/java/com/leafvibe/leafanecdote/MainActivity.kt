package com.leafvibe.leafanecdote

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

private val LeafGreen = Color(0xFF28734A)
private val LeafBrown = Color(0xFF9A704B)
private data class Entry(val category: String, val title: String, val detail: String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); setContent { AppScreen() } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppScreen() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("leafanecdote_local", 0) }
    fun load(): List<Entry> = try {
        val arr = JSONArray(prefs.getString("entries", "[]"))
        (0 until arr.length()).map { val o=arr.getJSONObject(it); Entry(o.optString("category"),o.optString("title"),o.optString("detail")) }
    } catch (_: Exception) { emptyList() }
    var entries by remember { mutableStateOf(load()) }
    var category by remember { mutableStateOf("Anecdote") }
    var title by remember { mutableStateOf("") }
    var detail by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Enregistrement local activé.") }
    fun save(items: List<Entry>) {
        entries=items
        val arr=JSONArray()
        items.forEach { arr.put(JSONObject().put("category",it.category).put("title",it.title).put("detail",it.detail)) }
        prefs.edit().putString("entries",arr.toString()).apply()
    }
    MaterialTheme(colorScheme=lightColorScheme(primary=LeafGreen,secondary=LeafBrown)) {
        Scaffold(topBar={ CenterAlignedTopAppBar(title={ Text("LeafAnecdote") }) }) { pad ->
            Column(Modifier.fillMaxSize().padding(pad).padding(16.dp), verticalArrangement=Arrangement.spacedBy(12.dp)) {
                Text("Tes récits, tes découvertes",style=MaterialTheme.typography.headlineSmall)
                Text("Écris et classe tes anecdotes, histoires mystérieuses, récits drôles ou histoires d’horreur. Tout reste sur ton téléphone.")
                ExposedDropdownMenuBox(expanded=expanded,onExpandedChange={expanded=it}) {
                    OutlinedTextField(value=category,onValueChange={},readOnly=true,label={Text("Type d’histoire")},modifier=Modifier.menuAnchor().fillMaxWidth(),trailingIcon={ExposedDropdownMenuDefaults.TrailingIcon(expanded)})
                    ExposedDropdownMenu(expanded=expanded,onDismissRequest={expanded=false}) {
                        DropdownMenuItem(text={Text("Anecdote")},onClick={category="Anecdote";expanded=false})
                        DropdownMenuItem(text={Text("Histoire drôle")},onClick={category="Histoire drôle";expanded=false})
                        DropdownMenuItem(text={Text("Mystère")},onClick={category="Mystère";expanded=false})
                        DropdownMenuItem(text={Text("Horreur")},onClick={category="Horreur";expanded=false})
                        DropdownMenuItem(text={Text("Découverte")},onClick={category="Découverte";expanded=false})
                    }
                }
                OutlinedTextField(value=title,onValueChange={title=it},label={Text("Titre de l’histoire")},modifier=Modifier.fillMaxWidth(),singleLine=true)
                OutlinedTextField(value=detail,onValueChange={detail=it},label={Text("Ton récit")},modifier=Modifier.fillMaxWidth(),minLines=3,maxLines=5)
                Button(onClick={
                    if(title.isNotBlank()) {
                        save(listOf(Entry(category,title.trim(),detail.trim()))+entries)
                        title="";detail="";status="Élément enregistré."
                    } else status="Ajoute d’abord un titre."
                },modifier=Modifier.fillMaxWidth()) { Text("Enregistrer l’histoire") }
                Text("Bibliothèque • ${entries.size}",style=MaterialTheme.typography.titleMedium)
                LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(entries) { index,item ->
                        ElevatedCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                                Text(item.category,style=MaterialTheme.typography.labelMedium,color=LeafGreen)
                                Text(item.title,style=MaterialTheme.typography.titleMedium)
                                if(item.detail.isNotBlank()) Text(item.detail)
                                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick={
                                        val send=Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,"${item.title}\n${item.detail}")
                                        context.startActivity(Intent.createChooser(send,"Partager"))
                                    }) { Text("Partager") }
                                    TextButton(onClick={save(entries.filterIndexed { i,_ -> i!=index })}) { Text("Supprimer") }
                                }
                            }
                        }
                    }
                }
                Text(status,style=MaterialTheme.typography.bodySmall)
            }
        }
    }
}
