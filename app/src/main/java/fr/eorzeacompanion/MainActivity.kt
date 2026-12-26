package fr.eorzeacompanion

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalUriHandler
import kotlinx.coroutines.launch
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Night = Color(0xFF090D19)
private val Panel = Color(0xFF151C2D)
private val Panel2 = Color(0xFF26334F)
private val Gold = Color(0xFFD8B66A)
private val Violet = Color(0xFF9A83E8)
private val Muted = Color(0xFF9AA7BD)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { EorzeaApp() }
    }
}

private data class Gear(val slot: String, val item: String, val level: Int, val symbol: String)

@Composable
fun EorzeaApp() {
    var page by remember { mutableStateOf("Personnage") }
    var name by remember { mutableStateOf("") }
    var world by remember { mutableStateOf("Ragnarok") }
    var searching by remember { mutableStateOf(false) }
    var matches by remember { mutableStateOf<List<LodestoneCharacter>>(emptyList()) }
    var selectedProfile by remember { mutableStateOf<LodestoneProfile?>(null) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var news by remember { mutableStateOf<List<LodestoneNews>>(emptyList()) }
    var newsLoading by remember { mutableStateOf(true) }
    var newsError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    LaunchedEffect(Unit) {
        try { news = LodestoneRepository.loadNews() }
        catch (e: Exception) { newsError = "Impossible de charger les actualités pour le moment." }
        finally { newsLoading = false }
    }
    val pages = listOf("Personnage", "Équipement", "Jobs", "Compagnie", "Actus")
    MaterialTheme(colorScheme = darkColorScheme(background = Night, surface = Panel, primary = Gold, secondary = Violet, onBackground = Color.White, onSurface = Color.White)) {
        Scaffold(containerColor = Night, bottomBar = {
            NavigationBar(containerColor = Color(0xFF101626)) {
                val icons = listOf(Icons.Default.Person, Icons.Default.Shield, Icons.Default.AutoAwesome, Icons.Default.Groups, Icons.Default.Feed)
                pages.forEachIndexed { index, label ->
                    NavigationBarItem(selected = page == label, onClick = { page = label },
                        icon = { Icon(icons[index], contentDescription = label) }, label = { Text(label, fontSize = 10.sp) },
                        colors = NavigationBarItemDefaults.colors(selectedIconColor = Gold, selectedTextColor = Gold, indicatorColor = Panel2, unselectedIconColor = Muted, unselectedTextColor = Muted))
                }
            }
        }) { inset ->
            Column(Modifier.fillMaxSize().padding(inset).verticalScroll(rememberScrollState())) {
                Header()
                SearchBox(name, { name = it }, world, { world = it }) {
                    searchError = null
                    selectedProfile = null
                    matches = emptyList()
                    if (name.isBlank()) {
                        searchError = "Saisis le nom du personnage."
                    } else {
                        searching = true
                        scope.launch {
                            try {
                                matches = LodestoneRepository.searchCharacters(name, world)
                                if (matches.isEmpty()) searchError = "Aucun personnage trouvé. Vérifie le nom, le monde et la visibilité du profil."
                            } catch (e: Exception) {
                                searchError = "La recherche Lodestone a échoué. Vérifie ta connexion internet et réessaie."
                            } finally { searching = false }
                        }
                    }
                }
                if (searching) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp), color = Gold)
                searchError?.let { Text(it, color = Color(0xFFFF9A8B), fontSize = 11.sp, modifier = Modifier.padding(16.dp)) }
                if (matches.isNotEmpty()) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).background(Panel, RoundedCornerShape(14.dp)).padding(10.dp)) {
                        Text("PERSONNAGES TROUVÉS", color = Gold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        matches.forEach { candidate ->
                            TextButton(onClick = {
                                searching = true
                                scope.launch {
                                    try { selectedProfile = LodestoneRepository.loadProfile(candidate); matches = emptyList() }
                                    catch (e: Exception) { searchError = "Impossible de lire ce profil Lodestone." }
                                    finally { searching = false }
                                }
                            }, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.weight(1f)) {
                                    Text(candidate.name, color = Color.White)
                                    Text(candidate.world, color = Muted, fontSize = 10.sp)
                                }
                                Icon(Icons.Default.ChevronRight, null, tint = Gold)
                            }
                        }
                    }
                }
                when (page) {
                    "Personnage" -> CharacterScreen(selectedProfile)
                    "Équipement" -> EquipmentScreen(selectedProfile)
                    "Jobs" -> JobsScreen(selectedProfile)
                    "Compagnie" -> CompanyScreen(selectedProfile)
                    else -> NewsScreen(news, newsLoading, newsError) { url -> uriHandler.openUri(url) }
                }
                if (selectedProfile == null) Text("AUCUN PERSONNAGE CHARGÉ • DONNÉES NON AFFICHÉES", color = Muted, fontSize = 9.sp, letterSpacing = 0.5.sp, modifier = Modifier.align(Alignment.CenterHorizontally).padding(18.dp))
            }
        }
    }
}

@Composable
private fun Header() {
    Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(42.dp).background(Brush.linearGradient(listOf(Gold, Violet)), CircleShape), contentAlignment = Alignment.Center) { Text("✦", color = Night, fontSize = 25.sp) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("EORZEA", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
            Text("COMPANION", color = Gold, fontSize = 10.sp, letterSpacing = 3.sp)
        }
        Icon(Icons.Default.Search, null, tint = Muted)
    }
}

@Composable
private fun SearchBox(name: String, onName: (String) -> Unit, world: String, onWorld: (String) -> Unit, onSearch: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).background(Panel, RoundedCornerShape(18.dp)).padding(15.dp)) {
        Text("TROUVER UN PERSONNAGE", color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(value = name, onValueChange = onName, modifier = Modifier.fillMaxWidth(), placeholder = { Text("Prénom et nom du personnage", color = Muted, fontSize = 13.sp) }, singleLine = true, shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Gold, unfocusedBorderColor = Panel2, focusedTextColor = Color.White, unfocusedTextColor = Color.White, cursorColor = Gold))
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                    Icon(Icons.Default.Public, null, tint = Gold); Spacer(Modifier.width(6.dp)); Text(world); Spacer(Modifier.weight(1f)); Icon(Icons.Default.ExpandMore, null)
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    listOf("Alpha", "Cerberus", "Lich", "Louisoix", "Moogle", "Odin", "Omega", "Phantom", "Phoenix", "Raiden", "Ragnarok", "Sagittarius", "Shiva", "Spriggan", "Twintania", "Zodiark").forEach { w -> DropdownMenuItem(text = { Text(w) }, onClick = { onWorld(w); expanded = false }) }
                }
            }
            Spacer(Modifier.width(8.dp))
            Button(onClick = onSearch, colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Night), shape = RoundedCornerShape(12.dp)) {
                Icon(Icons.Default.Search, null); Spacer(Modifier.width(4.dp)); Text("Chercher", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun CharacterScreen(profile: LodestoneProfile?) {
    Column(Modifier.padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(15.dp))
        Box(Modifier.fillMaxWidth().height(220.dp).background(Brush.linearGradient(listOf(Color(0xFF293451), Color(0xFF171A30), Color(0xFF38294B))), RoundedCornerShape(20.dp)), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (!profile?.avatar.isNullOrBlank()) {
                    AsyncImage(model = profile?.avatar, contentDescription = "Portrait Lodestone", modifier = Modifier.size(100.dp).background(Panel2, CircleShape), contentScale = ContentScale.Crop)
                } else {
                    Box(Modifier.size(100.dp).background(Brush.linearGradient(listOf(Color(0xFF6D5B91), Color(0xFF26334F))), CircleShape), contentAlignment = Alignment.Center) { Text("⚔", fontSize = 52.sp, color = Gold) }
                }
                Spacer(Modifier.height(10.dp))
                Text(profile?.name ?: "Recherche un personnage", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(profile?.let { it.world + (it.dataCenter?.let { dc -> "  •  $dc" } ?: "  •  Europe") } ?: "Nom et monde requis", color = Muted, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                Surface(color = Color(0xFF3B3159), shape = RoundedCornerShape(20.dp)) {
                    Text(if (profile == null) "✦ En attente d'un profil" else "✦ Profil Lodestone public", color = Color(0xFFE0D0FF), fontSize = 11.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        if (profile != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Stat("ILVL", profile.averageItemLevel?.toString() ?: "—", "Moyenne équipement", Modifier.weight(1f))
                Stat("NIVEAU", profile.activeLevel?.toString() ?: "—", profile.activeJob ?: "Job actif", Modifier.weight(1f))
                Stat("SOCIÉTÉ", if (profile.freeCompany.isNullOrBlank()) "—" else "FC", profile.freeCompany ?: "Non renseignée", Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
            Section("INFORMATIONS DU PERSONNAGE")
            Info("Source", "FINAL FANTASY XIV Lodestone")
            Info("Centre de données", profile.dataCenter ?: "Non renseigné")
            Info("Race / clan / genre", profile.raceClanGender ?: "Non renseigné")
            Info("Anniversaire", profile.nameday ?: "Non renseigné")
            Info("Titre", profile.title ?: "Aucun titre renseigné")
            Info("Grande compagnie", profile.grandCompany?.take(48)?.ifBlank { "Non renseignée" } ?: "Non renseignée")
            Info("Compagnie libre", profile.freeCompany ?: "Non renseignée")
            Info("Job actif", profile.activeJob ?: "Non renseigné")
            Info("Niveau actif", profile.activeLevel?.toString() ?: "Non renseigné")
            if (profile.description.isNotBlank()) Info("Présentation", profile.description.take(120))
        } else {
            Section("PROFIL")
            Text("Recherche un personnage public pour afficher ses informations réelles. Les données de démonstration ont été retirées de cette fiche.", color = Muted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun Stat(label: String, value: String, sub: String, modifier: Modifier) {
    Column(modifier.background(Panel, RoundedCornerShape(13.dp)).padding(11.dp)) {
        Text(label, color = Muted, fontSize = 9.sp); Text(value, color = Gold, fontSize = 21.sp, fontWeight = FontWeight.Bold)
        Text(sub, color = Muted, fontSize = 9.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Section(label: String) {
    Text(label, color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp, modifier = Modifier.padding(vertical = 10.dp))
}

@Composable
private fun Info(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Muted, fontSize = 12.sp, modifier = Modifier.weight(0.38f))
        Text(value, color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(0.62f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
    HorizontalDivider(color = Panel2)
}

@Composable
private fun EquipmentScreen(profile: LodestoneProfile?) {
    Column(Modifier.padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(15.dp))
        if (profile == null) {
            Text("Recherche un personnage pour afficher son équipement réel.", color = Muted, fontSize = 12.sp)
        } else {
            Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(16.dp)).padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Column { Text("ILVL MOYEN ESTIMÉ", color = Muted, fontSize = 10.sp); Text(profile.averageItemLevel?.toString() ?: "—", color = Gold, fontSize = 30.sp, fontWeight = FontWeight.Bold) }
                Column(horizontalAlignment = Alignment.End) { Text("PERSONNAGE", color = Muted, fontSize = 10.sp); Text(profile.name, color = Color.White, fontSize = 13.sp) }
            }
            Section("ÉQUIPEMENT PORTÉ")
            if (profile.gear.isEmpty()) {
                Text("Le Lodestone ne fournit pas de détail d'équipement lisible pour ce profil.", color = Muted, fontSize = 12.sp)
            } else {
                profile.gear.forEach { item ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).background(Panel, RoundedCornerShape(12.dp)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (!item.icon.isNullOrBlank()) AsyncImage(model = item.icon, contentDescription = item.slot, modifier = Modifier.size(38.dp), contentScale = ContentScale.Fit)
                        else Box(Modifier.size(38.dp).background(Panel2, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) { Text("✧", color = Gold, fontSize = 19.sp) }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(item.slot, color = Muted, fontSize = 9.sp)
                            Text(item.name, color = Color.White, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        Text(item.itemLevel?.let { "IL $it" } ?: "—", color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private fun jobCategory(name: String): String {
    val normalized = name.lowercase()
    return when (normalized) {
        "paladin", "guerrier", "chevalier noir", "pistosabreur" -> "TANKS"
        "mage blanc", "érudit", "astromancien", "sage" -> "SOIGNEURS"
        "moine", "chevalier dragon", "ninja", "samouraï", "faucheur", "rôdeur" -> "DPS PHYSIQUES • MÊLÉE"
        "barde", "machiniste", "danseur" -> "DPS PHYSIQUES • DISTANCE"
        "mage noir", "invocateur", "mage rouge", "pictomancien", "mage bleu" -> "DPS MAGIQUES"
        "maître bestial" -> "JOBS À PART"
        "menuisier", "forgeron", "armurier", "orfèvre", "tanneur", "couturier", "alchimiste", "cuisinier" -> "ARTISANS"
        "mineur", "botaniste", "pêcheur" -> "RÉCOLTEURS"
        else -> "AUTRES JOBS"
    }
}

@Composable
private fun JobsScreen(profile: LodestoneProfile?) {
    val categories = listOf(
        "TANKS",
        "SOIGNEURS",
        "DPS PHYSIQUES • MÊLÉE",
        "DPS PHYSIQUES • DISTANCE",
        "DPS MAGIQUES",
        "JOBS À PART",
        "ARTISANS",
        "RÉCOLTEURS",
        "AUTRES JOBS"
    )
    Column(Modifier.padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(14.dp))
        Section("JOBS & CLASSES")
        if (profile == null) {
            Text("Recherche un personnage pour charger ses niveaux de jobs.", color = Muted, fontSize = 12.sp)
        } else if (profile.jobs.isEmpty()) {
            Text("Les niveaux de jobs n'ont pas pu être lus sur cette page Lodestone.", color = Muted, fontSize = 12.sp)
        } else {
            categories.forEach { category ->
                val jobsInCategory = profile.jobs
                    .filter { jobCategory(it.name) == category }
                    .sortedByDescending { it.level }
                if (jobsInCategory.isNotEmpty()) {
                    Section(category)
                    jobsInCategory.forEach { job ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp)
                                .background(Panel, RoundedCornerShape(12.dp)).padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!job.icon.isNullOrBlank()) {
                                AsyncImage(model = job.icon, contentDescription = job.name, modifier = Modifier.size(32.dp), contentScale = ContentScale.Fit)
                            } else {
                                Box(Modifier.size(32.dp).background(Panel2, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                                    Text("✧", color = Gold, fontSize = 20.sp)
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(job.name, color = Color.White, modifier = Modifier.weight(1f), fontSize = 13.sp)
                            Text("NIV. " + job.level, color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompanyScreen(profile: LodestoneProfile?) {
    Column(Modifier.padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(16.dp))
        Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(18.dp)).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("✥", color = Gold, fontSize = 42.sp)
            Text(profile?.freeCompany ?: "Aucune compagnie renseignée", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(profile?.let { it.world + (it.dataCenter?.let { dc -> "  •  $dc" } ?: "  •  Europe") } ?: "Serveur inconnu", color = Muted, fontSize = 12.sp)
            Spacer(Modifier.height(10.dp)); Text("Compagnie libre", color = Violet, fontSize = 12.sp)
        }
        Section("INFORMATIONS")
        if (profile == null) Text("Recherche un personnage pour consulter sa compagnie libre.", color = Muted, fontSize = 12.sp)
        else {
            Info("Compagnie libre", profile.freeCompany ?: "Non renseignée sur le profil")
            Info("Grande compagnie", profile.grandCompany ?: "Non renseignée")
            Info("Monde", profile.world)
            Info("Centre de données", profile.dataCenter ?: "Non renseigné")
        }
    }
}

@Composable
private fun NewsScreen(items: List<LodestoneNews>, loading: Boolean, error: String?, onOpen: (String) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(14.dp))
        Section("ACTUALITÉS OFFICIELLES")
        Text("Informations et annonces du Lodestone", color = Muted, fontSize = 11.sp)
        if (loading) {
            Spacer(Modifier.height(16.dp))
            LinearProgressIndicator(Modifier.fillMaxWidth(), color = Gold)
        }
        error?.let { Text(it, color = Color(0xFFFF9A8B), modifier = Modifier.padding(vertical = 12.dp)) }
        if (!loading && items.isEmpty() && error == null) {
            Text("Aucune actualité disponible pour le moment.", color = Muted, modifier = Modifier.padding(vertical = 16.dp))
        }
        items.forEach { article ->
            Column(Modifier.fillMaxWidth().padding(top = 10.dp).background(Panel, RoundedCornerShape(14.dp)).padding(14.dp)) {
                Text(article.date, color = Violet, fontSize = 10.sp)
                Spacer(Modifier.height(5.dp))
                Text(article.title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                if (article.summary.isNotBlank()) {
                    Spacer(Modifier.height(5.dp))
                    Text(article.summary, color = Muted, fontSize = 11.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                TextButton(onClick = { onOpen(article.url) }) {
                    Text("Lire sur le Lodestone", color = Gold)
                    Icon(Icons.Default.OpenInNew, null, tint = Gold)
                }
            }
        }
        Text("Source : Lodestone News — agrégateur des annonces officielles.", color = Muted, fontSize = 9.sp, modifier = Modifier.padding(vertical = 16.dp))
    }
}
