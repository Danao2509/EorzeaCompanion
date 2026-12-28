package fr.eorzeacompanion

import androidx.compose.foundation.border
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.request.ImageRequest
import coil.request.CachePolicy
import coil.compose.rememberAsyncImagePainter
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

private fun refreshedCharacterImage(context: android.content.Context, url: String?, profile: LodestoneProfile?): ImageRequest? {
    if (url.isNullOrBlank()) return null
    // Conserver l'URL Lodestone intacte : certains CDN refusent les paramètres ajoutés.
    // Les caches Coil sont désactivés pour forcer le rechargement de l'image.
    return ImageRequest.Builder(context)
        .data(url)
        .memoryCachePolicy(CachePolicy.DISABLED)
        .diskCachePolicy(CachePolicy.DISABLED)
        .crossfade(false)
        .build()
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { EorzeaApp() }
    }
}


private fun profileToJson(profile: LodestoneProfile): String {
    val jobs = org.json.JSONArray()
    profile.jobs.forEach { job ->
        jobs.put(org.json.JSONObject().put("name", job.name).put("level", job.level).put("icon", job.icon))
    }
    val gear = org.json.JSONArray()
    profile.gear.forEach { item ->
        gear.put(org.json.JSONObject().put("slot", item.slot).put("name", item.name)
            .put("itemLevel", item.itemLevel).put("icon", item.icon).put("stats", org.json.JSONArray(item.stats))
            .put("materia", org.json.JSONArray(item.materia)).put("materiaSlots", item.materiaSlots))
    }
    return org.json.JSONObject()
        .put("id", profile.id).put("name", profile.name).put("world", profile.world)
        .put("dataCenter", profile.dataCenter).put("avatar", profile.avatar).put("banner", profile.banner)
        .put("description", profile.description).put("profileUrl", profile.profileUrl)
        .put("jobs", jobs).put("gear", gear).put("freeCompany", profile.freeCompany)
        .put("activeJob", profile.activeJob).put("activeLevel", profile.activeLevel)
        .put("grandCompany", profile.grandCompany).put("raceClanGender", profile.raceClanGender)
        .put("nameday", profile.nameday).put("title", profile.title).put("diagnostics", profile.diagnostics).toString()
}

private fun profileFromJson(json: String): LodestoneProfile? = try {
    val obj = org.json.JSONObject(json)
    val jobsJson = obj.optJSONArray("jobs") ?: org.json.JSONArray()
    val gearJson = obj.optJSONArray("gear") ?: org.json.JSONArray()
    val jobs = (0 until jobsJson.length()).mapNotNull { i ->
        jobsJson.optJSONObject(i)?.let { LodestoneJob(it.optString("name"), it.optInt("level"), it.optString("icon").takeIf(String::isNotBlank)) }
    }
    val gear = (0 until gearJson.length()).mapNotNull { i ->
        gearJson.optJSONObject(i)?.let { item ->
            LodestoneGear(item.optString("slot"), item.optString("name"),
                if (item.isNull("itemLevel")) null else item.optInt("itemLevel"),
                item.optString("icon").takeIf(String::isNotBlank),
                (item.optJSONArray("stats") ?: org.json.JSONArray()).let { arr -> (0 until arr.length()).map { arr.optString(it) } },
                (item.optJSONArray("materia") ?: org.json.JSONArray()).let { arr -> (0 until arr.length()).map { arr.optString(it) } },
                if (item.isNull("materiaSlots")) null else item.optInt("materiaSlots"))
        }
    }
    LodestoneProfile(
        id = obj.getString("id"), name = obj.getString("name"), world = obj.optString("world"),
        dataCenter = obj.optString("dataCenter").takeIf(String::isNotBlank),
        avatar = obj.optString("avatar").takeIf(String::isNotBlank),
        banner = obj.optString("banner").takeIf(String::isNotBlank),
        description = obj.optString("description"), profileUrl = obj.optString("profileUrl"),
        jobs = jobs, gear = gear,
        freeCompany = obj.optString("freeCompany").takeIf(String::isNotBlank),
        activeJob = obj.optString("activeJob").takeIf(String::isNotBlank),
        activeLevel = if (obj.isNull("activeLevel")) null else obj.optInt("activeLevel"),
        grandCompany = obj.optString("grandCompany").takeIf(String::isNotBlank),
        raceClanGender = obj.optString("raceClanGender").takeIf(String::isNotBlank),
        nameday = obj.optString("nameday").takeIf(String::isNotBlank),
        title = obj.optString("title").takeIf(String::isNotBlank),
        diagnostics = obj.optString("diagnostics")
    )
} catch (_: Exception) { null }

private data class Gear(val slot: String, val item: String, val level: Int, val symbol: String)

@Composable
fun EorzeaApp() {
    var page by remember { mutableStateOf("Personnage") }
    var name by remember { mutableStateOf("") }
    var dataCenter by remember { mutableStateOf("Chaos") }
    var world by remember { mutableStateOf("Ragnarok") }
    var searching by remember { mutableStateOf(false) }
    var matches by remember { mutableStateOf<List<LodestoneCharacter>>(emptyList()) }
    var selectedProfile by remember { mutableStateOf<LodestoneProfile?>(null) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var news by remember { mutableStateOf<List<LodestoneNews>>(emptyList()) }
    var newsLoading by remember { mutableStateOf(true) }
    var newsError by remember { mutableStateOf<String?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("eorzea_companion", android.content.Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current

    LaunchedEffect(Unit) {
        val savedId = prefs.getString("character_id", null)
        if (!savedId.isNullOrBlank()) {
            val cached = prefs.getString("character_profile_json", null)?.let(::profileFromJson)
            if (cached != null) selectedProfile = cached
            val savedCharacter = LodestoneCharacter(
                id = savedId,
                name = prefs.getString("character_name", cached?.name ?: "") ?: "",
                world = prefs.getString("character_world", cached?.world ?: "Ragnarok") ?: "Ragnarok",
                dataCenter = prefs.getString("character_dc", cached?.dataCenter ?: "Chaos"),
                avatar = prefs.getString("character_avatar", cached?.avatar),
                profileUrl = prefs.getString("character_url", cached?.profileUrl ?: "https://eu.finalfantasyxiv.com/lodestone/character/$savedId/") ?: "https://eu.finalfantasyxiv.com/lodestone/character/$savedId/"
            )
            name = savedCharacter.name
            world = savedCharacter.world
            dataCenter = savedCharacter.dataCenter ?: "Chaos"
            // Show the saved profile immediately; refresh it quietly in the background.
            try {
                val refreshed = LodestoneRepository.loadProfile(savedCharacter)
                selectedProfile = refreshed
                prefs.edit().putString("character_profile_json", profileToJson(refreshed)).apply()
                searchError = null
            } catch (_: Exception) {
                if (cached == null) searchError = "Le personnage mémorisé n'a pas pu être actualisé. Vérifie ta connexion."
            }
        }
        try { news = LodestoneRepository.loadNews() }
        catch (_: Exception) { newsError = "Impossible de charger les actualités pour le moment." }
        finally { newsLoading = false }
    }

    val pages = listOf("Personnage", "Équipement", "Jobs", "À faire", "Compagnie", "Actus")
    MaterialTheme(colorScheme = darkColorScheme(background = Night, surface = Panel, primary = Gold, secondary = Violet, onBackground = Color.White, onSurface = Color.White)) {
        Scaffold(containerColor = Night, bottomBar = {
            NavigationBar(containerColor = Color(0xFF101626)) {
                val icons = listOf(Icons.Default.Person, Icons.Default.Shield, Icons.Default.AutoAwesome, Icons.Default.Checklist, Icons.Default.Groups, Icons.Default.Feed)
                pages.forEachIndexed { index, label ->
                    NavigationBarItem(selected = page == label, onClick = { page = label },
                        icon = { if (label == "Actus") RedMeteor() else Icon(icons[index], contentDescription = label) }, label = { Text(label, fontSize = 9.sp) },
                        colors = NavigationBarItemDefaults.colors(selectedIconColor = Gold, selectedTextColor = Gold, indicatorColor = Panel2, unselectedIconColor = Muted, unselectedTextColor = Muted))
                }
            }
        }) { inset ->
            Column(Modifier.fillMaxSize().padding(inset)) {
                Header()
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                    if (page == "Personnage") {
                        SearchBox(name, { name = it }, dataCenter, { selected ->
                            dataCenter = selected
                            world = if (selected == "Chaos") "Ragnarok" else "Odin"
                        }, world, { world = it }) {
                            searchError = null
                            matches = emptyList()
                            if (name.isBlank()) {
                                searchError = "Saisis le nom du personnage."
                            } else {
                                searching = true
                                scope.launch {
                                    try {
                                        matches = LodestoneRepository.searchCharacters(name, world)
                                        if (matches.isEmpty()) searchError = "Aucun personnage trouvé. Vérifie le nom, le centre de données et la visibilité du profil."
                                    } catch (_: Exception) {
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
                                        prefs.edit()
                                            .putString("character_id", candidate.id)
                                            .putString("character_name", candidate.name)
                                            .putString("character_world", candidate.world)
                                            .putString("character_dc", candidate.dataCenter ?: dataCenter)
                                            .putString("character_avatar", candidate.avatar)
                                            .putString("character_url", candidate.profileUrl)
                                            .apply()
                                        scope.launch {
                                            try {
                                                val loaded = LodestoneRepository.loadProfile(candidate)
                                                selectedProfile = loaded
                                                prefs.edit().putString("character_profile_json", profileToJson(loaded)).apply()
                                                matches = emptyList()
                                                searchError = null
                                            } catch (_: Exception) { searchError = "Impossible de lire ce profil Lodestone." }
                                            finally { searching = false }
                                        }
                                    }, modifier = Modifier.fillMaxWidth()) {
                                        Column(Modifier.weight(1f)) {
                                            Text(candidate.name, color = Color.White)
                                            Text(candidate.world + (candidate.dataCenter?.let { " • $it" } ?: ""), color = Muted, fontSize = 10.sp)
                                        }
                                        Icon(Icons.Default.ChevronRight, null, tint = Gold)
                                    }
                                }
                            }
                        }
                    }
                    when (page) {
                        "Personnage" -> CharacterScreen(selectedProfile)
                        "Équipement" -> EquipmentScreen(selectedProfile)
                        "Jobs" -> JobsScreen(selectedProfile)
                        "À faire" -> SuggestedScreen(selectedProfile)
                        "Compagnie" -> CompanyScreen(selectedProfile)
                        else -> NewsScreen(news, newsLoading, newsError) { url -> uriHandler.openUri(url) }
                    }
                    if (selectedProfile == null && page != "Actus") {
                        Text("AUCUN PERSONNAGE CHARGÉ • Ouvre l'onglet Personnage pour en rechercher un.", color = Muted, fontSize = 9.sp, letterSpacing = 0.3.sp, modifier = Modifier.align(Alignment.CenterHorizontally).padding(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun Header() {
    Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(46.dp).background(Brush.linearGradient(listOf(Gold, Violet)), CircleShape), contentAlignment = Alignment.Center) { Image(painter = painterResource(id = R.drawable.eorzea_icon_foreground), contentDescription = "Icône Eorzea Companion", modifier = Modifier.fillMaxSize().clip(CircleShape), contentScale = ContentScale.Crop) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("EORZEA", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
            Text("COMPANION", color = Gold, fontSize = 10.sp, letterSpacing = 3.sp)
        }
        Icon(Icons.Default.Search, null, tint = Muted)
    }
}

@Composable
private fun SearchBox(
    name: String,
    onName: (String) -> Unit,
    dataCenter: String,
    onDataCenter: (String) -> Unit,
    world: String,
    onWorld: (String) -> Unit,
    onSearch: () -> Unit
) {
    var dcExpanded by remember { mutableStateOf(false) }
    var worldExpanded by remember { mutableStateOf(false) }
    val worldsByDc = mapOf(
        "Chaos" to listOf("Cerberus", "Louisoix", "Moogle", "Omega", "Phantom", "Ragnarok", "Sagittarius", "Spriggan"),
        "Light" to listOf("Alpha", "Lich", "Odin", "Phoenix", "Raiden", "Shiva", "Twintania", "Zodiark")
    )
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).background(Panel, RoundedCornerShape(18.dp)).padding(15.dp)) {
        Text("TROUVER UN PERSONNAGE", color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(value = name, onValueChange = onName, modifier = Modifier.fillMaxWidth(), placeholder = { Text("Prénom et nom du personnage", color = Muted, fontSize = 13.sp) }, singleLine = true, shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Gold, unfocusedBorderColor = Panel2, focusedTextColor = Color.White, unfocusedTextColor = Color.White, cursorColor = Gold))
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                OutlinedButton(onClick = { dcExpanded = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                    Text(dataCenter, color = Color.White, fontSize = 12.sp); Spacer(Modifier.weight(1f)); Icon(Icons.Default.ExpandMore, null, tint = Gold)
                }
                DropdownMenu(expanded = dcExpanded, onDismissRequest = { dcExpanded = false }) {
                    worldsByDc.keys.forEach { dc -> DropdownMenuItem(text = { Text(dc) }, onClick = { onDataCenter(dc); dcExpanded = false }) }
                }
            }
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) {
                OutlinedButton(onClick = { worldExpanded = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                    Text(world, color = Color.White, fontSize = 12.sp); Spacer(Modifier.weight(1f)); Icon(Icons.Default.ExpandMore, null, tint = Gold)
                }
                DropdownMenu(expanded = worldExpanded, onDismissRequest = { worldExpanded = false }) {
                    (worldsByDc[dataCenter] ?: emptyList()).forEach { server ->
                        DropdownMenuItem(text = { Text(server) }, onClick = { onWorld(server); worldExpanded = false })
                    }
                }
            }
        }
        Spacer(Modifier.height(9.dp))
        Button(onClick = onSearch, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Night), shape = RoundedCornerShape(12.dp)) {
            Icon(Icons.Default.Search, null); Spacer(Modifier.width(6.dp)); Text("Chercher sur $world", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun CharacterScreen(profile: LodestoneProfile?) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val uriHandler = LocalUriHandler.current
    Column(Modifier.padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(15.dp))
        Box(Modifier.fillMaxWidth().height(220.dp).background(Brush.linearGradient(listOf(Color(0xFF293451), Color(0xFF171A30), Color(0xFF38294B))), RoundedCornerShape(20.dp)), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (!profile?.avatar.isNullOrBlank()) {
                    AsyncImage(model = refreshedCharacterImage(context, profile?.avatar, profile), contentDescription = "Portrait Lodestone", modifier = Modifier.size(100.dp).background(Panel2, CircleShape), contentScale = ContentScale.Crop)
                } else {
                    Box(Modifier.size(100.dp).background(Brush.linearGradient(listOf(Color(0xFF6D5B91), Color(0xFF26334F))), CircleShape), contentAlignment = Alignment.Center) { Text("⚔", fontSize = 52.sp, color = Gold) }
                }
                Spacer(Modifier.height(10.dp))
                Text(profile?.name ?: "Recherche un personnage", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(profile?.let { it.world + (it.dataCenter?.let { dc -> "  •  $dc" } ?: "  •  Europe") } ?: "Nom et monde requis", color = Muted, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))

                if (profile == null) {
                    Surface(color = Color(0xFF3B3159), shape = RoundedCornerShape(20.dp)) {
                        Text("✦ En attente d'un profil", color = Color(0xFFE0D0FF), fontSize = 11.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
                    }
                } else {
                    Surface(
                        onClick = { uriHandler.openUri(profile.profileUrl) },
                        color = Color(0xFF3B3159),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.OpenInNew, contentDescription = null, tint = Color(0xFFE0D0FF), modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Profil Lodestone", color = Color(0xFFE0D0FF), fontSize = 11.sp)
                        }
                    }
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
    val context = androidx.compose.ui.platform.LocalContext.current
    var selectedGear by remember { mutableStateOf<LodestoneGear?>(null) }
    var bannerImageStatus by remember(profile?.id) { mutableStateOf("En attente du chargement") }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(15.dp))
        if (profile == null) {
            Text("Recherche un personnage pour afficher son équipement réel.", color = Muted, fontSize = 12.sp)
        } else {
            Row(
                Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("ILVL MOYEN", color = Muted, fontSize = 10.sp, letterSpacing = 1.sp)
                    Text(profile.averageItemLevel?.toString() ?: "—", color = Gold, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(profile.activeJob?.uppercase() ?: "PERSONNAGE", color = Muted, fontSize = 10.sp)
                    Text(profile.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    profile.activeLevel?.let { Text("Niveau $it", color = Gold, fontSize = 11.sp) }
                }
            }

            Section("ÉQUIPEMENT PORTÉ")
            if (profile.gear.isEmpty()) {
                Text("Aucun détail d'équipement n'a pu être chargé.", color = Muted, fontSize = 12.sp)
            } else {
                val leftSlots = listOf("Arme principale", "Tête", "Torse", "Mains", "Jambes", "Pieds")
                val rightSlots = listOf("Arme secondaire", "Boucles d'oreilles", "Collier", "Bracelets", "Bague 1", "Bague 2", "Cristal de job")
                val gearBySlot = profile.gear.associateBy { it.slot }
                val leftItems = leftSlots.mapNotNull { gearBySlot[it] }
                val rightItems = rightSlots.mapNotNull { gearBySlot[it] }

                Row(
                    Modifier.fillMaxWidth().height(440.dp).background(
                        Brush.verticalGradient(listOf(Color(0xFF111A2B), Color(0xFF0C1221))),
                        RoundedCornerShape(18.dp)
                    ).padding(horizontal = 5.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Column(
                        Modifier.weight(0.9f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        leftItems.forEach { GearIconTile(it) { selectedGear = it } }
                    }
                    Column(
                        Modifier.weight(2.2f).fillMaxHeight().padding(horizontal = 3.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        val activeJobName = profile.activeJob
                            ?: profile.jobs.firstOrNull { it.level > 0 && it.level == profile.activeLevel }?.name
                        if (!profile.title.isNullOrBlank()) {
                            Text(profile.title, color = Gold, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(bottom = 3.dp))
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(bottom = 7.dp)) {
                            Text(activeJobName ?: "Job non renseigné", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            profile.activeLevel?.let { Text("Niv. $it", color = Gold, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                        }
                        Box(
                            Modifier.fillMaxWidth().weight(1f)
                                .background(Night, RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!profile.banner.isNullOrBlank()) {
                                AsyncImage(
                                    model = refreshedCharacterImage(context, profile.banner, profile),
                                    contentDescription = "Personnage en pied",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop,
                                    onSuccess = { bannerImageStatus = "OK — image téléchargée" },
                                    onError = { bannerImageStatus = "ÉCHEC — ${it.result.throwable.javaClass.simpleName}: ${it.result.throwable.message.orEmpty().take(140)}" }
                                )
                            } else if (!profile.avatar.isNullOrBlank()) {
                                AsyncImage(
                                    model = refreshedCharacterImage(context, profile.avatar, profile),
                                    contentDescription = "Portrait du personnage",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop,
                                    onSuccess = { bannerImageStatus = "OK — avatar utilisé en secours" },
                                    onError = { bannerImageStatus = "ÉCHEC — ${it.result.throwable.javaClass.simpleName}: ${it.result.throwable.message.orEmpty().take(140)}" }
                                )
                            } else {
                                Text("✦", color = Gold, fontSize = 64.sp)
                            }
                        }
                    }
                    Column(
                        Modifier.weight(0.9f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        rightItems.forEach { GearIconTile(it) { selectedGear = it } }
                    }
                }
                Text("Appuie sur une pièce pour afficher ses détails.", color = Muted, fontSize = 9.sp,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 5.dp))
            }

            val equipmentStatEntries = profile.gear.flatMap { gear ->
                gear.stats.mapNotNull { line ->
                    val match = Regex("^\\s*(.+?)\\s*[:：]\\s*(\\d+)\\s*$").find(line)
                    match?.let { it.groupValues[1].trim() to (it.groupValues[2].toIntOrNull() ?: 0) }
                }
            }.filter { it.first.isNotBlank() && it.second > 0 }
            val totalEquipmentStats = equipmentStatEntries
                .groupBy { it.first.lowercase() }
                .map { (_, entries) -> entries.first().first to entries.sumOf { it.second } }
                .sortedBy { it.first.lowercase() }

            Section("STATISTIQUES CUMULÉES DE L'ÉQUIPEMENT")
            if (totalEquipmentStats.isEmpty()) {
                Text("Les statistiques des pièces équipées n'ont pas pu être récupérées.", color = Muted, fontSize = 12.sp)
            } else {
                val coveredPieces = profile.gear.count { it.stats.isNotEmpty() }
                Text("$coveredPieces pièce(s) avec statistiques récupérées", color = Muted, fontSize = 10.sp,
                    modifier = Modifier.padding(bottom = 8.dp))
                totalEquipmentStats.chunked(2).forEach { rowStats ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowStats.forEach { (name, value) ->
                            Column(
                                Modifier.weight(1f).padding(bottom = 8.dp)
                                    .background(Panel, RoundedCornerShape(12.dp)).padding(11.dp)
                            ) {
                                Text(name, color = Muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(value.toString(), color = Gold, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (rowStats.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                Text(
                    "Somme des caractéristiques de base indiquées sur les pièces équipées. Les statistiques naturelles du personnage et les bonus de matérias ne sont pas inclus.",
                    color = Muted, fontSize = 9.sp, lineHeight = 13.sp
                )
            }
            Section("DIAGNOSTIC IMAGES (BUILD 74)")
            Text("Affichage : $bannerImageStatus", color = if (bannerImageStatus.startsWith("OK")) Gold else Muted, fontSize = 10.sp)
            Text("Avatar : ${profile.avatar ?: "ABSENT"}", color = Muted, fontSize = 8.sp, lineHeight = 11.sp)
            Text("Portrait : ${profile.banner ?: "ABSENT"}", color = Muted, fontSize = 8.sp, lineHeight = 11.sp)
            Text(profile.diagnostics.take(1800), color = Muted, fontSize = 8.sp, lineHeight = 11.sp)
        }
        Spacer(Modifier.height(16.dp))
    }

    selectedGear?.let { item ->
        AlertDialog(
            onDismissRequest = { selectedGear = null },
            containerColor = Panel,
            title = { Text(item.name, color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Start
                    ) {
                        if (!item.icon.isNullOrBlank()) {
                            AsyncImage(model = item.icon, contentDescription = item.name,
                                modifier = Modifier.size(64.dp), contentScale = ContentScale.Fit)
                            Spacer(Modifier.width(14.dp))
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(item.slot, color = Muted, fontSize = 12.sp)
                            Text(item.itemLevel?.let { "Niveau d'objet : $it" } ?: "Niveau d'objet indisponible",
                                color = Gold, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    HorizontalDivider(color = Panel2)
                    val descriptionLines = item.stats.filter { it.startsWith("Description —") }
                        .map { it.removePrefix("Description —").trim() }
                    val attributeLines = item.stats.filterNot { it.startsWith("Description —") }
                    Text("CARACTÉRISTIQUES & BONUS", color = Gold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    if (attributeLines.isNotEmpty()) {
                        attributeLines.chunked(2).forEach { pair ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                pair.forEach { line ->
                                    Text(line, color = Color.White, fontSize = 11.sp, lineHeight = 16.sp,
                                        modifier = Modifier.weight(1f))
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    } else {
                        Text("Les caractéristiques détaillées ne sont pas encore disponibles pour cet objet.",
                            color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
                    }
                    descriptionLines.forEach { effect ->
                        Text(effect, color = Gold, fontSize = 11.sp, lineHeight = 16.sp,
                            fontWeight = FontWeight.Medium, modifier = Modifier.fillMaxWidth())
                    }
                    if (item.slot != "Cristal de job") {
                        HorizontalDivider(color = Panel2)
                        Text("CHASSES & MATÉRIAS", color = Gold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        val slotCount = item.materiaSlots
                        if (slotCount != null && slotCount > 0) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                repeat(slotCount.coerceAtMost(5)) { index ->
                                    val filled = index < item.materia.size
                                    Box(Modifier.size(13.dp)
                                        .background(if (filled) Gold else Color.Transparent, androidx.compose.foundation.shape.CircleShape)
                                        .border(1.dp, Gold, androidx.compose.foundation.shape.CircleShape))
                                }
                                Text("$slotCount chasse(s)", color = Muted, fontSize = 10.sp)
                            }
                        } else {
                            Text("Nombre de chasses indisponible", color = Muted, fontSize = 10.sp)
                        }
                        if (item.materia.isNotEmpty()) {
                            item.materia.forEach { materia ->
                                Text(materia, color = Color.White, fontSize = 11.sp, lineHeight = 16.sp,
                                    modifier = Modifier.fillMaxWidth())
                            }
                        } else {
                            Text("Aucune matéria sertie détectée sur le profil Lodestone.",
                                color = Muted, fontSize = 10.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedGear = null }) { Text("FERMER", color = Gold) }
            }
        )
    }
}

@Composable
private fun GearIconTile(item: LodestoneGear, onClick: () -> Unit) {
    Column(
        Modifier.clickable(onClick = onClick).padding(vertical = 1.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(40.dp).background(
                Brush.linearGradient(listOf(Color(0xFF4779A8), Color(0xFF18365D))),
                RoundedCornerShape(8.dp)
            ).padding(3.dp),
            contentAlignment = Alignment.Center
        ) {
            if (!item.icon.isNullOrBlank()) {
                AsyncImage(model = item.icon, contentDescription = item.slot, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            } else {
                Text("✧", color = Gold, fontSize = 21.sp)
            }
        }
        Text(
            item.itemLevel?.let { it.toString() } ?: "—",
            color = Gold,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

private fun jobCategory(name: String): String {
    val normalized = name.lowercase().trim()
    return when (normalized) {
        "paladin", "guerrier", "chevalier noir", "pistosabreur" -> "TANKS"
        "mage blanc", "érudit", "astromancien", "sage" -> "SOIGNEURS"
        "moine", "chevalier dragon", "ninja", "samouraï", "faucheur", "rôdeur", "maître bestial" -> "DPS DE MÊLÉE"
        "barde", "machiniste", "danseur" -> "DPS PHYSIQUES À DISTANCE"
        "mage noir", "invocateur", "mage rouge", "pictomancien", "mage bleu" -> "DPS MAGIQUES À DISTANCE"
        "menuisier", "forgeron", "armurier", "orfèvre", "tanneur", "couturier", "alchimiste", "cuisinier" -> "DISCIPLINES DE LA MAIN"
        "mineur", "botaniste", "pêcheur" -> "DISCIPLINES DE LA TERRE"
        else -> "AUTRES"
    }
}

@Composable
private fun JobsScreen(profile: LodestoneProfile?) {
    val categories = listOf(
        "TANKS",
        "SOIGNEURS",
        "DPS DE MÊLÉE",
        "DPS PHYSIQUES À DISTANCE",
        "DPS MAGIQUES À DISTANCE",
        "DISCIPLINES DE LA MAIN",
        "DISCIPLINES DE LA TERRE"
    )
    Column(Modifier.padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(14.dp))
        Section("JOBS & PROGRESSION")
        if (profile == null) {
            Text("Recherche un personnage pour charger ses niveaux de jobs.", color = Muted, fontSize = 12.sp)
        } else if (profile.jobs.isEmpty()) {
            Text("Les niveaux de jobs n'ont pas pu être lus sur cette page Lodestone.", color = Muted, fontSize = 12.sp)
            Text(profile.diagnostics, color = Muted, fontSize = 10.sp)
        } else {
            val combatCategories = categories.take(5)
            val combatJobs = profile.jobs.filter { jobCategory(it.name) in combatCategories }
            val craftJobs = profile.jobs.filter { jobCategory(it.name) == "DISCIPLINES DE LA MAIN" }
            val gatherJobs = profile.jobs.filter { jobCategory(it.name) == "DISCIPLINES DE LA TERRE" }
            val knownJobs = profile.jobs.count { it.level >= 0 }
            val maxLevelJobs = profile.jobs.count { it.level >= 100 }
            val activeKey = profile.activeJob?.lowercase()?.filter { it.isLetterOrDigit() }
            val activeJob = profile.jobs.firstOrNull {
                val key = it.name.lowercase().filter { ch -> ch.isLetterOrDigit() }
                !activeKey.isNullOrBlank() && (key == activeKey || key.contains(activeKey) || activeKey.contains(key))
            }

            if (!profile.activeJob.isNullOrBlank()) {
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 10.dp)
                        .background(Panel2, RoundedCornerShape(14.dp))
                        .border(1.dp, Gold.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (activeJob?.icon.isNullOrBlank()) {
                        Box(Modifier.size(42.dp).background(Panel, RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) {
                            Text("✧", color = Gold, fontSize = 22.sp)
                        }
                    } else {
                        AsyncImage(model = activeJob?.icon, contentDescription = profile.activeJob, modifier = Modifier.size(42.dp), contentScale = ContentScale.Fit)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("JOB ACTIF", color = Gold, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        Text(profile.activeJob, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                    Text("Niv. ${profile.activeLevel ?: activeJob?.level ?: "—"}", color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                listOf(
                    "COMBAT" to combatJobs,
                    "ARTISANAT" to craftJobs,
                    "RÉCOLTE" to gatherJobs
                ).forEach { (label, jobs) ->
                    Column(
                        Modifier.weight(1f).background(Panel, RoundedCornerShape(11.dp)).padding(vertical = 10.dp, horizontal = 7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(label, color = Muted, fontSize = 8.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text("${jobs.count { it.level >= 0 }}/${jobs.size}", color = Gold, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Text("$knownJobs/${profile.jobs.size} niveaux lus • $maxLevelJobs jobs niveau 100", color = Muted, fontSize = 10.sp, modifier = Modifier.padding(top = 8.dp, bottom = 8.dp))

            var selectedTab by remember { mutableStateOf("JOBS") }
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 10.dp)
                    .background(Panel, RoundedCornerShape(12.dp)).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("JOBS", "MÉTIERS").forEach { tab ->
                    val selected = selectedTab == tab
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(9.dp))
                            .background(if (selected) Panel2 else Color.Transparent)
                            .clickable { selectedTab = tab }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(tab, color = if (selected) Gold else Muted, fontSize = 12.sp,
                            fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    }
                }
            }
            val visibleCategories = if (selectedTab == "JOBS") categories.take(5) else categories.drop(5)
            visibleCategories.forEach { category ->
                val jobsInCategory = profile.jobs.filter { jobCategory(it.name) == category }
                if (jobsInCategory.isNotEmpty()) {
                    Section(category)
                    jobsInCategory.chunked(4).forEach { rowJobs ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            rowJobs.forEach { job ->
                                val isActive = !activeKey.isNullOrBlank() &&
                                    job.name.lowercase().filter { it.isLetterOrDigit() }.let { key ->
                                        key == activeKey || key.contains(activeKey) || activeKey.contains(key)
                                    }
                                val unavailable = job.level <= 0
                                Column(
                                    Modifier.weight(1f)
                                        .then(if (isActive) Modifier.background(Panel2, RoundedCornerShape(10.dp)).border(1.dp, Gold, RoundedCornerShape(10.dp)) else Modifier.background(Panel, RoundedCornerShape(10.dp)))
                                        .alpha(if (unavailable) 0.42f else 1f)
                                        .padding(vertical = 7.dp, horizontal = 3.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    if (!job.icon.isNullOrBlank()) {
                                        AsyncImage(model = job.icon, contentDescription = job.name, modifier = Modifier.size(38.dp), contentScale = ContentScale.Fit)
                                    } else {
                                        Box(Modifier.size(38.dp).background(Panel2, RoundedCornerShape(7.dp)), contentAlignment = Alignment.Center) {
                                            Text("✧", color = Gold, fontSize = 20.sp)
                                        }
                                    }
                                    Text(job.name, color = if (isActive) Gold else Color.White, fontSize = 8.sp, fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium, maxLines = 2, minLines = 2, lineHeight = 9.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        when { job.level < 0 -> "Niv. indisponible"; job.level == 0 -> "Non débloqué"; else -> "Nv. ${job.level}" },
                                        color = if (job.level > 0) Gold else Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold
                                    )
                                    if (job.level >= 0) {
                                        LinearProgressIndicator(
                                            progress = { job.level.coerceIn(0, 100) / 100f },
                                            modifier = Modifier.fillMaxWidth(0.82f).height(3.dp),
                                            color = if (isActive) Gold else Violet, trackColor = Night
                                        )
                                    }
                                }
                            }
                            repeat(4 - rowJobs.size) { Spacer(Modifier.weight(1f)) }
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
private fun RedMeteor() {
    Box(Modifier.size(25.dp).background(
        Brush.radialGradient(listOf(Color(0xFFFFB1A2), Color(0xFFE53935), Color(0xFF7F101B))), CircleShape
    ), contentAlignment = Alignment.Center) {
        Text("✦", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SuggestionCard(icon: String, title: String, description: String, accent: Color = Gold) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp).background(Panel, RoundedCornerShape(14.dp)).padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(38.dp).background(accent.copy(alpha = 0.15f), RoundedCornerShape(11.dp)), contentAlignment = Alignment.Center) { Text(icon, fontSize = 20.sp) }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(3.dp))
            Text(description, color = Muted, fontSize = 11.sp, lineHeight = 15.sp)
        }
    }
}

@Composable
private fun SuggestedScreen(profile: LodestoneProfile?) {
    Column(Modifier.padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(14.dp))
        Section("TON CARNET D'AVENTURE")
        if (profile == null) {
            Text("Recherche ton personnage pour recevoir des suggestions adaptées à sa progression.", color = Muted, fontSize = 12.sp)
            SuggestionCard("✦", "Prépare ton aventure", "Une fois ton personnage chargé, cette page mettra en avant des pistes selon tes jobs, ton équipement et tes métiers.")
        } else {
            Text("Quelques pistes pour " + profile.name, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text("Suggestions calculées à partir des informations publiques du Lodestone.", color = Muted, fontSize = 10.sp)
            Spacer(Modifier.height(8.dp))
            val combatJobs = profile.jobs.filter { jobCategory(it.name) in listOf("TANKS", "SOIGNEURS", "DPS DE MÊLÉE", "DPS PHYSIQUES À DISTANCE", "DPS MAGIQUES À DISTANCE") }
            val craftJobs = profile.jobs.filter { jobCategory(it.name) == "ARTISANAT" }
            val gatherJobs = profile.jobs.filter { jobCategory(it.name) == "RÉCOLTE" }
            val highestCombat = combatJobs.maxByOrNull { it.level }
            val lowestCombat = combatJobs.minByOrNull { it.level }
            if (profile.averageItemLevel == null) {
                SuggestionCard("🛡️", "Vérifier ton équipement", "Le niveau moyen n'a pas pu être calculé. Consulte ton équipement en jeu pour repérer les pièces à améliorer.", Color(0xFFE6A34A))
            } else {
                SuggestionCard("⚔️", "Faire le point sur ton équipement", "Ton ILVL moyen estimé est de " + profile.averageItemLevel + ". Compare-le aux récompenses accessibles dans tes contenus habituels.")
            }
            if (highestCombat != null) {
                SuggestionCard("🏆", "Poursuivre avec ton job principal", highestCombat.name + " est ton job de combat le plus avancé (niveau " + highestCombat.level + "). Tu peux poursuivre sa progression ou préparer les contenus adaptés à son niveau.", Violet)
            }
            if (lowestCombat != null && lowestCombat.level < (highestCombat?.level ?: lowestCombat.level)) {
                SuggestionCard("✨", "Découvrir un autre rôle", lowestCombat.name + " est au niveau " + lowestCombat.level + ". Essaie quelques missions pour varier ton rôle et compléter tes options en groupe.")
            }
            if (craftJobs.isNotEmpty()) {
                val bestCrafter = craftJobs.maxByOrNull { it.level }
                SuggestionCard("🔨", "Développer l'artisanat", craftJobs.size.toString() + " métier(s) d'artisanat détecté(s). " + (bestCrafter?.name ?: "Tes artisans") + " est le plus avancé. Pense aux recettes et commandes adaptées à son niveau.", Gold)
            }
            if (gatherJobs.isNotEmpty()) {
                val bestGatherer = gatherJobs.maxByOrNull { it.level }
                SuggestionCard("⛏️", "Partir en récolte", gatherJobs.size.toString() + " métier(s) de récolte détecté(s). " + (bestGatherer?.name ?: "Tes récolteurs") + " est le plus avancé. Repère les ressources utiles à tes recettes.", Color(0xFF79BFA0))
            }
            SuggestionCard("📅", "Faire un tour des défis", "Pense à consulter les défis quotidiens et hebdomadaires, les missions de chasse et les objectifs de tes activités en cours. Leur disponibilité n'est pas synchronisée avec le jeu.", Violet)
            val companyText = if (profile.freeCompany.isNullOrBlank()) "Aucune compagnie libre n'est affichée sur ton profil. Tu peux vérifier tes contacts et activités de groupe en jeu." else "Tu appartiens à " + profile.freeCompany + ". Regarde les activités et événements proposés par ta compagnie libre."
            SuggestionCard("🤝", "Retrouver ta communauté", companyText, Gold)
        }
    }
}

@Composable
private fun NewsScreen(items: List<LodestoneNews>, loading: Boolean, error: String?, onOpen: (String) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            RedMeteor()
            Spacer(Modifier.width(9.dp))
            Column {
                Text("LES NOUVELLES D'ÉORZÉA", color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Text("Actualités et annonces officielles", color = Muted, fontSize = 10.sp)
            }
        }
        if (loading) {
            Spacer(Modifier.height(16.dp))
            LinearProgressIndicator(Modifier.fillMaxWidth(), color = Gold)
        }
        error?.let { Text(it, color = Color(0xFFFF9A8B), modifier = Modifier.padding(vertical = 12.dp)) }
        if (!loading && items.isEmpty() && error == null) {
            SuggestionCard("📜", "Rien de nouveau pour le moment", "Les dernières annonces n'ont pas encore été récupérées.", Violet)
        }
        items.forEach { article ->
            Row(Modifier.fillMaxWidth().padding(top = 9.dp).background(Brush.linearGradient(listOf(Color(0xFF1B2438), Panel)), RoundedCornerShape(14.dp)).padding(12.dp), verticalAlignment = Alignment.Top) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("☛", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(3.dp))
                    Box(Modifier.size(7.dp).background(Color(0xFFE34A43), CircleShape))
                }
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f)) {
                    Text(article.date, color = Violet, fontSize = 9.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(article.title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 17.sp)
                    if (article.summary.isNotBlank()) {
                        Spacer(Modifier.height(5.dp))
                        Text(article.summary, color = Muted, fontSize = 10.sp, lineHeight = 14.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                    TextButton(onClick = { onOpen(article.url) }, contentPadding = PaddingValues(horizontal = 0.dp, vertical = 2.dp)) {
                        Text("Lire l'annonce", color = Gold, fontSize = 11.sp)
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.Default.OpenInNew, null, tint = Gold, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }
        Text("Source : Lodestone News — agrégateur des annonces officielles.", color = Muted, fontSize = 9.sp, modifier = Modifier.padding(vertical = 16.dp))
    }
}
