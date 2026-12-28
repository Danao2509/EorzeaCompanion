package fr.eorzeacompanion

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.net.URLEncoder

data class LodestoneCharacter(
    val id: String,
    val name: String,
    val world: String,
    val dataCenter: String?,
    val avatar: String?,
    val profileUrl: String
)

data class LodestoneJob(val name: String, val level: Int, val icon: String? = null)

data class LodestoneGear(
    val slot: String,
    val name: String,
    val itemLevel: Int?,
    val icon: String? = null,
    val stats: List<String> = emptyList(),
    val materia: List<String> = emptyList(),
    val materiaSlots: Int? = null
)

data class LodestoneProfile(
    val id: String,
    val name: String,
    val world: String,
    val dataCenter: String?,
    val avatar: String?,
    val banner: String?,
    val description: String,
    val profileUrl: String,
    val jobs: List<LodestoneJob> = emptyList(),
    val gear: List<LodestoneGear> = emptyList(),
    val freeCompany: String? = null,
    val activeJob: String? = null,
    val activeLevel: Int? = null,
    val grandCompany: String? = null,
    val raceClanGender: String? = null,
    val nameday: String? = null,
    val title: String? = null,
    val diagnostics: String = ""
) {
    val averageItemLevel: Int?
        get() {
            val levels = gear.filter { it.slot != "Cristal de job" }.mapNotNull { it.itemLevel }.filter { it > 0 }
            return if (levels.isEmpty()) null else levels.average().toInt()
        }
}

data class LodestoneNews(
    val title: String,
    val url: String,
    val date: String,
    val summary: String
)

private data class JobSelector(val label: String, val selector: String)
private data class ItemStatsResult(val stats: List<String>, val materiaSlots: Int?)

object LodestoneRepository {
    private const val BASE = "https://fr.finalfantasyxiv.com"
    private const val NEWS = "https://lodestonenews.com/news/topics?locale=fr&limit=20"
    private const val AGENT = "Mozilla/5.0 (iPhone; CPU iPhone OS 10_15_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/12.1.1 Mobile/14E304 Safari/605.1.15"

    private val jobSelectors = linkedMapOf(
        "PALADIN" to JobSelector("Paladin", ".character__content > div:nth-child(2) > div:nth-child(1) > ul:nth-child(2) > li:nth-child(1) > div:nth-child(2)"),
        "WARRIOR" to JobSelector("Guerrier", ".character__content > div:nth-child(2) > div:nth-child(1) > ul:nth-child(2) > li:nth-child(2) > div:nth-child(2)"),
        "DARKKNIGHT" to JobSelector("Chevalier noir", ".character__content > div:nth-child(2) > div:nth-child(1) > ul:nth-child(2) > li:nth-child(3) > div:nth-child(2)"),
        "GUNBREAKER" to JobSelector("Pistosabreur", ".character__content > div:nth-child(2) > div:nth-child(1) > ul:nth-child(2) > li:nth-child(4) > div:nth-child(2)"),
        "WHITEMAGE" to JobSelector("Mage blanc", ".character__content > div:nth-child(2) > div:nth-child(2) > ul:nth-child(2) > li:nth-child(1) > div:nth-child(2)"),
        "SCHOLAR" to JobSelector("Érudit", ".character__content > div:nth-child(2) > div:nth-child(2) > ul:nth-child(2) > li:nth-child(2) > div:nth-child(2)"),
        "ASTROLOGIAN" to JobSelector("Astromancien", ".character__content > div:nth-child(2) > div:nth-child(2) > ul:nth-child(2) > li:nth-child(3) > div:nth-child(2)"),
        "SAGE" to JobSelector("Sage", ".character__content > div:nth-child(2) > div:nth-child(2) > ul:nth-child(2) > li:nth-child(4) > div:nth-child(2)"),
        "MONK" to JobSelector("Moine", "div.clearfix:nth-child(3) > div:nth-child(1) > ul:nth-child(2) > li:nth-child(1) > div:nth-child(2)"),
        "DRAGOON" to JobSelector("Chevalier dragon", "div.clearfix:nth-child(3) > div:nth-child(1) > ul:nth-child(2) > li:nth-child(2) > div:nth-child(2)"),
        "NINJA" to JobSelector("Ninja", "div.clearfix:nth-child(3) > div:nth-child(1) > ul:nth-child(2) > li:nth-child(3) > div:nth-child(2)"),
        "SAMURAI" to JobSelector("Samouraï", "div.clearfix:nth-child(3) > div:nth-child(1) > ul:nth-child(2) > li:nth-child(4) > div:nth-child(2)"),
        "REAPER" to JobSelector("Faucheur", "div.clearfix:nth-child(3) > div:nth-child(1) > ul:nth-child(2) > li:nth-child(5) > div:nth-child(2)"),
        "VIPER" to JobSelector("Rôdeur", "div.clearfix:nth-child(3) > div:nth-child(1) > ul:nth-child(2) > li:nth-child(6) > div:nth-child(2)"),
        "BEASTMASTER" to JobSelector("Maître bestial", "div.clearfix:nth-child(3) > div:nth-child(1) > ul:nth-child(2) > li:nth-child(7) > div:nth-child(2)"),
        "BARD" to JobSelector("Barde", "div.clearfix:nth-child(3) > div:nth-child(2) > ul:nth-child(2) > li:nth-child(1) > div:nth-child(2)"),
        "MACHINIST" to JobSelector("Machiniste", "div.clearfix:nth-child(3) > div:nth-child(2) > ul:nth-child(2) > li:nth-child(2) > div:nth-child(2)"),
        "DANCER" to JobSelector("Danseur", "div.clearfix:nth-child(3) > div:nth-child(2) > ul:nth-child(2) > li:nth-child(3) > div:nth-child(2)"),
        "BLACKMAGE" to JobSelector("Mage noir", "ul.character__job:nth-child(4) > li:nth-child(1) > div:nth-child(2)"),
        "SUMMONER" to JobSelector("Invocateur", "ul.character__job:nth-child(4) > li:nth-child(2) > div:nth-child(2)"),
        "REDMAGE" to JobSelector("Mage rouge", "ul.character__job:nth-child(4) > li:nth-child(3) > div:nth-child(2)"),
        "PICTOMANCER" to JobSelector("Pictomancien", "ul.character__job:nth-child(4) > li:nth-child(4) > div:nth-child(2)"),
        "BLUEMAGE" to JobSelector("Mage bleu", "ul.character__job:nth-child(4) > li:nth-child(5) > div:nth-child(2)"),
        "CARPENTER" to JobSelector("Menuisier", "div.clearfix:nth-child(5) > div:nth-child(1) > ul:nth-child(2) > li:nth-child(1) > div:nth-child(2)"),
        "BLACKSMITH" to JobSelector("Forgeron", "div.clearfix:nth-child(5) > div:nth-child(1) > ul:nth-child(2) > li:nth-child(2) > div:nth-child(2)"),
        "ARMORER" to JobSelector("Armurier", "div.clearfix:nth-child(5) > div:nth-child(1) > ul:nth-child(2) > li:nth-child(3) > div:nth-child(2)"),
        "GOLDSMITH" to JobSelector("Orfèvre", "div.clearfix:nth-child(5) > div:nth-child(1) > ul:nth-child(2) > li:nth-child(4) > div:nth-child(2)"),
        "LEATHERWORKER" to JobSelector("Tanneur", "div.clearfix:nth-child(5) > div:nth-child(1) > ul:nth-child(2) > li:nth-child(5) > div:nth-child(2)"),
        "WEAVER" to JobSelector("Couturier", "div.clearfix:nth-child(5) > div:nth-child(1) > ul:nth-child(2) > li:nth-child(6) > div:nth-child(2)"),
        "ALCHEMIST" to JobSelector("Alchimiste", "div.clearfix:nth-child(5) > div:nth-child(1) > ul:nth-child(2) > li:nth-child(7) > div:nth-child(2)"),
        "CULINARIAN" to JobSelector("Cuisinier", "div.clearfix:nth-child(5) > div:nth-child(1) > ul:nth-child(2) > li:nth-child(8) > div:nth-child(2)"),
        "MINER" to JobSelector("Mineur", "div.clearfix:nth-child(5) > div:nth-child(2) > ul:nth-child(2) > li:nth-child(1) > div:nth-child(2)"),
        "BOTANIST" to JobSelector("Botaniste", "div.clearfix:nth-child(5) > div:nth-child(2) > ul:nth-child(2) > li:nth-child(2) > div:nth-child(2)"),
        "FISHER" to JobSelector("Pêcheur", "div.clearfix:nth-child(5) > div:nth-child(2) > ul:nth-child(2) > li:nth-child(3) > div:nth-child(2)")
    )

    private val gearSlots = listOf(
        "Arme principale", "Arme secondaire", "Tête", "Torse", "Mains", "Taille",
        "Jambes", "Pieds", "Boucles d'oreilles", "Collier", "Bracelets", "Bague 1", "Bague 2", "Cristal de job"
    )

    private fun connect(url: String) = Jsoup.connect(url)
        .userAgent(AGENT)
        .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8")
        .header("Accept-Language", "fr-FR,fr;q=0.9,en-US;q=0.8,en;q=0.7")
        .header("Upgrade-Insecure-Requests", "1")
        .header("Cache-Control", "no-cache")
        .header("Pragma", "no-cache")
        .timeout(30000)
        .followRedirects(true)
        .maxBodySize(5 * 1024 * 1024)

    private fun absoluteImage(doc: org.jsoup.nodes.Element, selector: String): String? =
        doc.selectFirst(selector)?.let { node ->
            node.absUrl("src").takeIf { it.startsWith("http") }
                ?: node.absUrl("data-src").takeIf { it.startsWith("http") }
        }

    suspend fun searchCharacters(name: String, world: String): List<LodestoneCharacter> = withContext(Dispatchers.IO) {
        require(name.trim().length >= 2) { "Saisis au moins deux caractères." }
        val query = URLEncoder.encode(name.trim(), "UTF-8")
        val server = URLEncoder.encode(world.trim(), "UTF-8")
        val doc = connect("$BASE/lodestone/character/?q=$query&worldname=$server&search_type=character").get()
        val entries = doc.select("div.entry")
        val found = LinkedHashMap<String, LodestoneCharacter>()
        entries.forEach { entry ->
            val href = entry.selectFirst("a.entry__link")?.absUrl("href")
                ?: entry.selectFirst("a[href*=/lodestone/character/]")?.absUrl("href")
                ?: return@forEach
            val id = Regex("/lodestone/character/(\\d+)/?").find(href)?.groupValues?.getOrNull(1)
                ?: return@forEach
            val charName = entry.selectFirst(".entry__name")?.text()?.trim()
                ?: entry.selectFirst("a.entry__link")?.text()?.trim()
                ?: return@forEach
            val worldText = entry.selectFirst(".entry__world")?.text()?.trim().orEmpty()
            val parsedWorld = Regex("^(.+?)\\s+\\[([^]]+)]").find(worldText)
            val actualWorld = parsedWorld?.groupValues?.getOrNull(1)?.trim().orEmpty().ifBlank { world }
            val dc = parsedWorld?.groupValues?.getOrNull(2)?.trim()
            val avatar = absoluteImage(entry, ".entry__chara__face > img")
            found[id] = LodestoneCharacter(id, charName, actualWorld, dc, avatar, "$BASE/lodestone/character/$id/")
        }
        // Fallback for minor Lodestone markup variations.
        if (found.isEmpty()) {
            doc.select("a[href*=/lodestone/character/]").forEach { link ->
                val href = link.absUrl("href").substringBefore("?")
                val id = Regex("/lodestone/character/(\\d+)/?").find(href)?.groupValues?.getOrNull(1)
                    ?: return@forEach
                val charName = link.selectFirst(".entry__name")?.text()?.trim()
                    ?: link.text().trim().takeIf { it.isNotBlank() }
                    ?: return@forEach
                found.putIfAbsent(id, LodestoneCharacter(id, charName, world, null, link.selectFirst("img")?.absUrl("src"), "$BASE/lodestone/character/$id/"))
            }
        }
        found.values.take(20)
    }

    suspend fun loadProfile(character: LodestoneCharacter): LodestoneProfile = withContext(Dispatchers.IO) {
        val profileUrl = character.profileUrl.replace("https://eu.finalfantasyxiv.com", "https://fr.finalfantasyxiv.com")
        val profileResponse = connect(profileUrl).execute()
        val doc = profileResponse.parse()
        val profileBodyText = doc.body()?.text().orEmpty()
        val profileClasses = doc.select("[class]").map { it.className() }.filter { it.isNotBlank() }.distinct().take(24).joinToString(",")
        val profileFetchDiagnostic = "Profil HTTP ${profileResponse.statusCode()} • final=${profileResponse.url()} • ${profileResponse.contentType()} • ${doc.title()} • ${profileBodyText.length} caractères • début: ${profileBodyText.take(420)} • classes: ${profileClasses}"
        val name = doc.selectFirst("div.frame__chara__box:nth-child(2) > .frame__chara__name")?.text()
            ?: doc.selectFirst(".frame__chara__name")?.text()
            ?: doc.selectFirst("meta[property=og:title]")?.attr("content")?.substringBefore(" |")
            ?: character.name
        // Toujours utiliser les images présentes dans la page fraîchement téléchargée.
        // Ne jamais retomber sur character.avatar : cette valeur vient de l'ancienne
        // recherche et peut conserver l'apparence de l'ancien job.
        val avatar = absoluteImage(doc, ".frame__chara__face img")
            ?: doc.selectFirst("meta[property=og:image]")?.attr("content")?.takeIf { it.startsWith("http") }
            ?: character.avatar
        // Image du personnage en pied, extraite de la page actuelle uniquement.
        val portrait = absoluteImage(doc, ".character__detail__image img")
            ?: absoluteImage(doc, ".js__image_popup img")
            ?: doc.selectFirst(".character__detail__image a, .js__image_popup a")?.absUrl("href")
                ?.takeIf { it.startsWith("http") }
            ?: avatar
        val worldText = doc.selectFirst("p.frame__chara__world")?.text().orEmpty()
        val worldMatch = Regex("^(.+?)\\s+\\[([^]]+)]").find(worldText)
        val world = worldMatch?.groupValues?.getOrNull(1)?.trim() ?: character.world
        val dc = worldMatch?.groupValues?.getOrNull(2)?.trim() ?: character.dataCenter
        val description = doc.selectFirst(".character__selfintroduction")?.text()
            ?: doc.selectFirst("meta[name=description]")?.attr("content").orEmpty()
        val freeCompany = doc.selectFirst(".character__freecompany__name > h4:nth-child(2) > a:nth-child(1)")?.text()?.trim()?.takeIf { it.isNotBlank() }
        val grandCompany = doc.selectFirst("div.character-block:nth-child(4) > div:nth-child(2) > p:nth-child(2)")?.text()?.trim()?.takeIf { it.isNotBlank() }
        val activeJobNode = doc.selectFirst(".character__class_icon > img:nth-child(1)")
        val activeJob = (activeJobNode?.attr("alt")?.takeIf { it.isNotBlank() }
            ?: activeJobNode?.attr("data-tooltip")?.takeIf { it.isNotBlank() })
        val activeLevelText = doc.selectFirst(".character__class__data > p:nth-child(1)")?.text().orEmpty()
        val activeLevel = Regex("(\\d+)").find(activeLevelText)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val raceClanGender = doc.selectFirst("div.character-block:nth-child(1) > div:nth-child(2) > p:nth-child(2)")?.text()?.trim()
        val nameday = doc.selectFirst(".character-block__birth")?.text()?.trim()
        val title = doc.selectFirst(".frame__chara__title")?.text()?.trim()
        val jobResult = loadJobs(profileUrl)
        val jobs = jobResult.first
        val gearResult = loadGearset(character.id)
        // Les tooltips d'équipement sont intégrés au HTML du profil Lodestone.
        val gear = gearResult.first.map { item ->
            val slotIndex = gearSlots.indexOf(item.slot)
            val tooltip = if (slotIndex >= 0) doc.selectFirst(".icon-c--$slotIndex .db-tooltip") else null
            val details = (item.stats + tooltip?.select("ul:nth-of-type(1) li, ul:nth-of-type(1) > li")?.map { it.text().replace(Regex("\\s+"), " ").trim() }.orEmpty())
                .filter { it.isNotBlank() && it != item.name && !it.equals(item.slot, true) }
                .distinct()
            val materia = tooltip?.select("ul:nth-of-type(2) > li")?.mapNotNull { li ->
                li.selectFirst("div:nth-child(2)")?.text()?.replace(Regex("\\s+"), " ")?.trim()
                    ?.takeIf { it.isNotBlank() && !it.equals("Aucune", true) }
            }?.distinct().orEmpty()
            item.copy(stats = details, materia = materia)
        }
        val gearSlotsFound = gear.size
        val gearTooltipsFound = gearResult.second
        val diagnostics = listOf(
            profileFetchDiagnostic,
            "Équipement : $gearSlotsFound pièces extraites sur 13 emplacements possibles • $gearTooltipsFound réponses HTTP réussies",
            jobResult.second,
            "Images : avatar=${avatar?.take(180) ?: "absent"} • portrait=${portrait?.take(180) ?: "absent"} • imageNodes=${doc.select(".character__detail__image img, .js__image_popup img, .frame__chara__face img").size}",
            "Page profil : ${doc.location()}"
        ).joinToString("\n")
        LodestoneProfile(
            id = character.id,
            name = name.trim(),
            world = world,
            dataCenter = dc,
            avatar = avatar,
            banner = portrait,
            description = description.trim(),
            profileUrl = profileUrl,
            jobs = jobs,
            gear = gear,
            freeCompany = freeCompany,
            activeJob = activeJob,
            activeLevel = activeLevel,
            grandCompany = grandCompany,
            raceClanGender = raceClanGender,
            nameday = nameday,
            title = title,
            diagnostics = diagnostics
        )
    }

    private fun normalizeJobName(value: String): String =
        value.lowercase().filter { it.isLetterOrDigit() }

    // Icônes de jobs haute résolution issues du jeu, utilisées lorsque Lodestone
    // ne fournit pas directement une URL d'image exploitable.
    private val jobIconAssets = mapOf(
        "Paladin" to "paladin", "Guerrier" to "warrior", "Chevalier noir" to "darkknight",
        "Pistosabreur" to "gunbreaker", "Mage blanc" to "whitemage", "Érudit" to "scholar",
        "Astromancien" to "astrologian", "Sage" to "sage", "Moine" to "monk",
        "Chevalier dragon" to "dragoon", "Ninja" to "ninja", "Samouraï" to "samurai",
        "Faucheur" to "reaper", "Rôdeur" to "viper", "Barde" to "bard",
        "Machiniste" to "machinist", "Danseur" to "dancer", "Mage noir" to "blackmage",
        "Invocateur" to "summoner", "Mage rouge" to "redmage", "Pictomancien" to "pictomancer",
        "Mage bleu" to "bluemage", "Menuisier" to "carpenter", "Forgeron" to "blacksmith",
        "Armurier" to "armorer", "Orfèvre" to "goldsmith", "Tanneur" to "leatherworker",
        "Couturier" to "weaver", "Alchimiste" to "alchemist", "Cuisinier" to "culinarian",
        "Mineur" to "miner", "Botaniste" to "botanist", "Pêcheur" to "fisher"
    )

    private fun fallbackJobIcon(label: String): String? {
        val asset = jobIconAssets[label] ?: return null
        return "https://raw.githubusercontent.com/xivapi/classjob-icons/master/icons/$asset.png"
    }

    private suspend fun loadJobs(profileUrl: String): Pair<List<LodestoneJob>, String> = withContext(Dispatchers.IO) {
        val url = profileUrl.trimEnd('/') + "/class_job/"
        val response = runCatching { connect(url).execute() }.getOrNull()
            ?: return@withContext emptyList<LodestoneJob>() to "Jobs : échec réseau lors du chargement"
        val doc = response.parse()
        val rows = doc.select("div.ldst__bg > div.character__job__role li, .character__job__role li")
        val parsed = rows.mapNotNull { row ->
            val nameNode = row.selectFirst("div.character__job__name, div.character__job__name-sp, [class*=character__job__name]")
                ?: return@mapNotNull null
            val name = nameNode.text().trim().substringBefore('(').trim()
            if (name.isBlank()) return@mapNotNull null

            val levelNode = row.selectFirst("div.character__job__level, [class*=character__job__level], [data-level]")
            val levelText = levelNode?.let { node ->
                node.attr("data-level").takeIf { it.isNotBlank() } ?: node.text().trim()
            }.orEmpty()
            val numericLevel = Regex("(?<!\\d)\\d{1,3}(?!\\d)").find(levelText)?.value?.toIntOrNull()
            val level = when {
                numericLevel != null -> numericLevel.coerceIn(0, 100)
                levelText == "—" || levelText == "-" -> 0
                else -> -1
            }

            val image = row.selectFirst("img")
            val iconFromImage = image?.let { img ->
                listOf("src", "data-src", "data-original", "data-lazy-src").firstNotNullOfOrNull { attr ->
                    img.attr(attr).takeIf { it.isNotBlank() }?.let { raw ->
                        if (raw.startsWith("http")) raw else if (raw.startsWith("//")) "https:$raw" else ""
                    }?.takeIf { it.startsWith("http") }
                } ?: img.attr("srcset").substringBefore(",").trim().substringBefore(" ") .let { raw ->
                    when {
                        raw.startsWith("http") -> raw
                        raw.startsWith("//") -> "https:$raw"
                        else -> ""
                    }
                }.takeIf { it.startsWith("http") }
            }
            val iconFromStyle = row.selectFirst("[style*=background]")?.attr("style")
                ?.let { Regex("url\\(['\\\"]?(.*?)['\\\"]?\\)").find(it)?.groupValues?.getOrNull(1) }
                ?.let { if (it.startsWith("//")) "https:$it" else it }
                ?.takeIf { it.startsWith("http") }
            LodestoneJob(name, level, iconFromImage ?: iconFromStyle)
        }

        val parsedByName = parsed.associateBy { normalizeJobName(it.name) }
        val jobs = jobSelectors.values.map { selector ->
            val key = normalizeJobName(selector.label)
            val classAliases = when (selector.label) {
                "Paladin" -> listOf("Gladiateur")
                "Guerrier" -> listOf("Maraudeur")
                "Mage blanc" -> listOf("Élémentaliste")
                "Moine" -> listOf("Pugiliste")
                "Ninja" -> listOf("Surineur")
                "Invocateur" -> listOf("Arcaniste")
                else -> emptyList()
            }.map(::normalizeJobName)
            val found = parsedByName[key]
                ?: classAliases.firstNotNullOfOrNull { alias -> parsedByName[alias] }
                ?: parsed.firstOrNull {
                    val parsedName = normalizeJobName(it.name)
                    parsedName.contains(key) || key.contains(parsedName)
                }
            val icon = found?.icon ?: fallbackJobIcon(selector.label)
            when {
                found != null -> found.copy(name = selector.label, icon = icon)
                else -> LodestoneJob(selector.label, -1, icon)
            }
        }
        val rowDiagnostics = rows.mapIndexed { index, row ->
            val nameNode = row.selectFirst("div.character__job__name, div.character__job__name-sp, [class*=character__job__name]")
            val levelNode = row.selectFirst("div.character__job__level, [class*=character__job__level], [data-level]")
            val levelText = levelNode?.let { node ->
                node.attr("data-level").takeIf { it.isNotBlank() } ?: node.text().trim()
            }.orEmpty()
            val name = nameNode?.text()?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
            val html = row.outerHtml().replace(Regex("\\s+"), " ").take(420)
            "${index + 1}. ${name.ifBlank { "(nom non reconnu)" }} | niveau='${levelText}' | niveauHTML=${levelNode?.outerHtml()?.replace(Regex("\\s+"), " ")?.take(220) ?: "ABSENT"} | ligne=${html}"
        }
        val diagnostics = buildString {
            append("Jobs HTTP ${response.statusCode()} • final=${response.url()} • ${doc.title()} • lignes jobs=${rows.size} • jobs reconnus=${parsed.size}/${jobSelectors.size} • niveaux lus=${parsed.count { it.level >= 0 }}/${parsed.size} • icônes de secours=${jobs.count { it.icon?.contains("raw.githubusercontent.com") == true }}")
            append("\\n--- DIAGNOSTIC JOBS DETAILLE ---\\n")
            append(rowDiagnostics.joinToString("\\n"))
        }
        jobs to diagnostics
    }

    /**
     * XIVAPI fournit les caractéristiques de base des objets depuis les données du jeu.
     * Le Lodestone donne l'objet équipé, mais ses pages de détail ne publient pas toujours
     * les lignes de statistiques avec une structure HTML stable.
     */
    private suspend fun loadItemStatsFromXivApi(itemName: String, equippedItemLevel: Int?): ItemStatsResult = withContext(Dispatchers.IO) {
        runCatching {
            val query = URLEncoder.encode("Name=\"$itemName\"", "UTF-8")
            val searchUrl = "https://v2.xivapi.com/api/search?sheets=Item&language=fr&fields=Name,LevelItem&query=$query"
            val searchBody = connect(searchUrl).ignoreContentType(true).execute().body()
            val searchJson = org.json.JSONObject(searchBody)
            val results = searchJson.optJSONArray("results") ?: return@runCatching ItemStatsResult(emptyList(), null)
            if (results.length() == 0) return@runCatching ItemStatsResult(emptyList(), null)
            val exactMatches = (0 until results.length()).mapNotNull { index ->
                results.optJSONObject(index)?.let { result ->
                    val resultFields = result.optJSONObject("fields")
                    val resultName = resultFields?.optString("Name").orEmpty()
                    val level = resultFields?.optInt("LevelItem", -1) ?: -1
                    Triple(result, resultName, level)
                }
            }.filter { it.second.equals(itemName, ignoreCase = true) }
            val chosen = exactMatches.firstOrNull { it.third == equippedItemLevel }?.first
                ?: exactMatches.firstOrNull()?.first
                ?: results.optJSONObject(0)
            val itemId = chosen?.optInt("row_id", 0) ?: 0
            if (itemId <= 0) return@runCatching ItemStatsResult(emptyList(), null)

            val fields = "Name,Description,LevelItem,BaseParam[].Name,BaseParamValue,MateriaSlotCount,IsAdvancedMeldingPermitted,PhysicalDamage,MagicalDamage,Defense,MagicDefense,Delay,BlockRate,Block"
            val detailUrl = "https://v2.xivapi.com/api/sheet/Item/$itemId?language=fr&fields=" +
                URLEncoder.encode(fields, "UTF-8")
            val detailBody = connect(detailUrl).ignoreContentType(true).execute().body()
            val itemFields = org.json.JSONObject(detailBody).optJSONObject("fields")
                ?: return@runCatching ItemStatsResult(emptyList(), null)
            val params = itemFields.optJSONArray("BaseParam") ?: JSONArray()
            val values = itemFields.optJSONArray("BaseParamValue") ?: JSONArray()
            val stats = mutableListOf<String>()
            for (index in 0 until minOf(params.length(), values.length())) {
                val param = params.optJSONObject(index) ?: continue
                val paramFields = param.optJSONObject("fields") ?: param
                val statName = paramFields.optString("Name").trim()
                val statValue = values.optInt(index, 0)
                if (statName.isNotBlank() && statValue > 0) {
                    stats += "$statName : $statValue"
                }
            }
            listOf("PhysicalDamage" to "Dégâts physiques", "MagicalDamage" to "Dégâts magiques", "Defense" to "Défense", "MagicDefense" to "Défense magique", "Delay" to "Délai", "BlockRate" to "Taux de blocage", "Block" to "Puissance de blocage").forEach { (key, label) ->
                val value = itemFields.optInt(key, 0)
                if (value > 0) stats.add("$label : $value")
            }
            // La description provient des données officielles du client via XIVAPI.
            // Elle peut contenir des effets particuliers (par exemple un bonus d'EXP).
            val description = itemFields.optString("Description").trim()
            if (description.isNotBlank()) {
                description.split(Regex("\\n+"))
                    .map { it.replace(Regex("\\s+"), " ").trim() }
                    .filter { it.isNotBlank() }
                    .forEach { line ->
                        if (!stats.any { it.equals(line, ignoreCase = true) }) {
                            stats += "Description — $line"
                        }
                    }
            }
            ItemStatsResult(stats, itemFields.optInt("MateriaSlotCount", -1).takeIf { it >= 0 })
        }.getOrDefault(ItemStatsResult(emptyList(), null))
    }

    private fun parseSoulCrystalDetails(doc: Document): List<String> {
        val text = doc.body()?.text()?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
        if (text.isBlank()) return emptyList()
        val details = mutableListOf<String>()

        // Les pages d'objet du Lodestone affichent le cristal comme un objet de job,
        // sans bonus d'attributs classiques. On conserve donc ses métadonnées dédiées.
        val type = Regex("Cristal d['’]âme", RegexOption.IGNORE_CASE)
            .find(text)?.value
        if (type != null) details += "Type — Cristal d’âme"

        val jobCode = Regex("\\b(?:PLD|WAR|DRK|GNB|WHM|SCH|AST|SGE|MNK|DRG|NIN|SAM|RPR|VPR|BRD|MCH|DNC|BLM|SMN|RDM|PCT|BLU)\\b")
            .find(text)?.value
        if (jobCode != null) details += "Job — $jobCode"

        val level = Regex("(?:Nv|Niveau)\\s*(\\d{1,3})", RegexOption.IGNORE_CASE)
            .find(text)?.groupValues?.getOrNull(1)
        if (level != null) details += "Niveau — $level"

        val description = Regex("(Ce joyau unique est attribué.*?)(?=Niveau d['’]objet|Disponible à l['’]achat|$)", RegexOption.IGNORE_CASE)
            .find(text)?.groupValues?.getOrNull(1)?.trim()
        if (!description.isNullOrBlank()) details += "Description — $description"

        if (text.contains("Indisponible à l'achat chez les PNJ", true) ||
            text.contains("Indisponible à l’achat chez les PNJ", true)) {
            details += "Achat chez les PNJ — Indisponible"
        }
        if (Regex("\\bInvendable\\b", RegexOption.IGNORE_CASE).containsMatchIn(text)) {
            details += "Vente — Invendable"
        }
        if (Regex("Marchés\\s*:\\s*non", RegexOption.IGNORE_CASE).containsMatchIn(text)) {
            details += "Marchés — Non"
        }
        return details.distinct()
    }

    private suspend fun loadGearset(characterId: String): Pair<List<LodestoneGear>, Int> = withContext(Dispatchers.IO) {
        val results = mutableListOf<LodestoneGear>()
        var successfulResponses = 0
        for (index in 0..13) {
            if (index == 5) continue // obsolete waist slot on current Lodestone
            val slot = gearSlots.getOrNull(index) ?: "Emplacement $index"
            val url = "$BASE/lodestone/character/$characterId/equipment/$index"
            val response = runCatching { connect(url).execute() }.getOrNull() ?: continue
            if (response.statusCode() !in 200..299) continue
            successfulResponses++
            val doc = response.parse()
            val name = doc.selectFirst("h1.db-view__header__detail__item-name")?.text()?.trim()
                ?.takeIf { it.isNotBlank() } ?: continue
            val itemLevel = doc.selectFirst("h3.db-view__item-level")?.text()
                ?.let { Regex("\\d+").find(it)?.value?.toIntOrNull() }
            val iconNode = doc.selectFirst("img.db-view__header__item-image--icon")
            val icon = iconNode?.let { it.absUrl("src").ifBlank { it.absUrl("data-src") } }
                ?.takeIf { it.startsWith("http") }

            // Les pages de détail Lodestone exposent les bonus dans des lignes de paramètres.
            // On lit les tableaux et blocs de paramètres plutôt que le tooltip du profil,
            // qui ne contient pas les statistiques complètes.
            val statRows = doc.select(
                ".db-view__item__param tr, .db-view__item__param__list tr, " +
                    ".db-view__item__detail tr, .db-view__item__status tr, " +
                    "table.db-view__item__param tr, .db-view__item__param li"
            ).mapNotNull { row ->
                val cells = row.select("th, td").map { it.text().replace(Regex("\\s+"), " ").trim() }
                    .filter { it.isNotBlank() }
                when {
                    cells.size >= 2 -> "${cells.first()} : ${cells.drop(1).joinToString(" / ")}"
                    else -> row.text().replace(Regex("\\s+"), " ").trim().takeIf { it.isNotBlank() }
                }
            }.filter { line ->
                line.length <= 100 && !line.equals(name, true) &&
                    !line.contains("Niveau d'objet", true) &&
                    !line.contains("Informations", true)
            }.distinct()

            // Priorité au HTML officiel ; si ses sélecteurs ne remontent rien,
            // récupération des caractéristiques de base via la base de données XIVAPI.
            val itemMetadata = if (slot == "Cristal de job") ItemStatsResult(parseSoulCrystalDetails(doc), null)
                else loadItemStatsFromXivApi(name, itemLevel)
            val resolvedStats = (statRows + itemMetadata.stats).distinct()
            results += LodestoneGear(slot, name, itemLevel, icon, resolvedStats, emptyList(), itemMetadata.materiaSlots)
        }
        results to successfulResponses
    }

    suspend fun loadNews(): List<LodestoneNews> = withContext(Dispatchers.IO) {
        val body = connect(NEWS).ignoreContentType(true).execute().body()
        val root = runCatching { org.json.JSONObject(body) }.getOrNull()
        val array = runCatching { JSONArray(body) }.getOrNull()
            ?: root?.optJSONArray("topics")
            ?: root?.optJSONArray("results")
            ?: root?.optJSONArray("data")
            ?: JSONArray()
        (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val title = item.optString("title").ifBlank { item.optString("name") }
            val rawUrl = item.optString("url").ifBlank { item.optString("link") }
            if (title.isBlank() || rawUrl.isBlank()) return@mapNotNull null
            val url = if (rawUrl.startsWith("http")) rawUrl else "$BASE$rawUrl"
            LodestoneNews(
                title,
                url.replace("http://", "https://"),
                item.optString("date").ifBlank { item.optString("published_at") }.ifBlank { item.optString("created_at") },
                item.optString("description").ifBlank { item.optString("summary") }.ifBlank { item.optString("body") }
            )
        }
    }
}
