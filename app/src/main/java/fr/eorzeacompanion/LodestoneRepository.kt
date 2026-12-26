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
    val icon: String? = null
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

object LodestoneRepository {
    private const val BASE = "https://fr.finalfantasyxiv.com"
    private const val NEWS = "https://lodestonenews.com/news/topics?locale=fr&limit=20"
    private const val AGENT = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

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
        val avatar = absoluteImage(doc, ".frame__chara__face > img") 
            ?: doc.selectFirst("meta[property=og:image]")?.attr("content")?.takeIf { it.startsWith("http") }
            ?: character.avatar
        val portrait = absoluteImage(doc, ".js__image_popup > img") ?: avatar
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
        val gear = parseGear(doc)
        val gearSlotsFound = (0..13).count { doc.selectFirst(".icon-c--$it") != null }
        val gearTooltipsFound = doc.select(".db-tooltip").size
        // Probe the community XIVAPI Lodestone parser as an independent data source.
        // This is diagnostic only for now; we will map its JSON after confirming its live response.
        val xivApiDiagnostic = runCatching {
            val apiResponse = Jsoup.connect("https://cafemaker.wakingsands.com/character/${character.id}?extended=1")
                .ignoreContentType(true)
                .userAgent(AGENT)
                .timeout(30000)
                .execute()
            val apiBody = apiResponse.body()
            val apiJson = org.json.JSONObject(apiBody)
            "XIVAPI HTTP ${apiResponse.statusCode()} • ${apiBody.length} caractères • clés: ${apiJson.keys().asSequence().take(30).joinToString(",")} • début: ${apiBody.take(700)}"
        }.getOrElse { "XIVAPI indisponible : ${it.javaClass.simpleName} • ${it.message ?: "erreur inconnue"}" }
        val diagnostics = listOf(
            profileFetchDiagnostic,
            "Équipement : $gearSlotsFound/14 blocs • $gearTooltipsFound tooltips • ${gear.size} pièces extraites",
            jobResult.second,
            xivApiDiagnostic,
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

    private suspend fun loadJobs(profileUrl: String): Pair<List<LodestoneJob>, String> = withContext(Dispatchers.IO) {
        val url = profileUrl.trimEnd('/') + "/class_job/"
        val response = runCatching { connect(url).execute() }.getOrNull()
            ?: return@withContext emptyList<LodestoneJob>() to "Jobs : échec réseau lors du chargement"
        val doc = response.parse()
        val matchedSelectors = jobSelectors.values.count { doc.selectFirst(it.selector) != null }
        val jobsText = doc.body()?.text().orEmpty()
        val jobsClasses = doc.select("[class]").map { it.className() }.filter { it.isNotBlank() }.distinct().take(24).joinToString(",")
        val diagnostics = "Jobs HTTP ${response.statusCode()} • final=${response.url()} • ${response.contentType()} • ${doc.title()} • ${doc.select("li").size} lignes li • $matchedSelectors/${jobSelectors.size} sélecteurs reconnus • ${jobsText.length} caractères • début: ${jobsText.take(320)} • classes: ${jobsClasses}"
        val jobs = jobSelectors.map { (_, selector) ->
            // Prefer the maintained Lodestone selector, then retry without strict
            // direct-child relationships in case the page gained wrapper nodes.
            val node = doc.selectFirst(selector.selector)
                ?: doc.selectFirst(selector.selector.replace(" > ", " "))
            if (node == null) {
                LodestoneJob(selector.label, -1, null)
            } else {
                val raw = node.text().trim()
                val level = Regex("\\b(\\d{1,3})\\b").find(raw)?.groupValues?.getOrNull(1)?.toIntOrNull()
                    ?: if (raw.isBlank() || raw == "—" || raw == "-") 0 else -1
                val row = node.parents().firstOrNull { it.tagName() == "li" }
                val iconNode = row?.selectFirst("img.js__tooltip, img")
                val icon = iconNode?.let { it.absUrl("src").ifBlank { it.absUrl("data-src") } }
                    ?.takeIf { it.startsWith("http") }
                LodestoneJob(selector.label, level, icon)
            }
        }
        jobs to diagnostics
    }


    private fun parseGear(doc: Document): List<LodestoneGear> {
        // Gearset data is embedded in the main character profile page (not a
        // separate /gearset endpoint). Use the maintained selectors first.
        return gearSlots.mapIndexedNotNull { index, slot ->
            val slotRoot = doc.selectFirst(".icon-c--$index") ?: return@mapIndexedNotNull null
            val tooltip = slotRoot.selectFirst(":scope > .db-tooltip")
                ?: slotRoot.selectFirst(".db-tooltip")

            val officialNameSelector = if (index == 13) {
                ".icon-c--13 > div:nth-child(3) > div:nth-child(1) > div:nth-child(1) > div:nth-child(1) > div:nth-child(1) > div:nth-child(2) > h2:nth-child(2)"
            } else {
                ".icon-c--$index > .db-tooltip > div:nth-child(1) > div:nth-child(1) > div:nth-child(1) > div:nth-child(1) > div:nth-child(2) > h2:nth-child(2)"
            }
            val nameNode = doc.selectFirst(officialNameSelector)
                ?: tooltip?.select("h2")?.lastOrNull()
                ?: slotRoot.select("h2").lastOrNull()
            val name = nameNode?.text()?.trim()?.takeIf { it.isNotBlank() }
                ?: return@mapIndexedNotNull null

            val levelNode = doc.selectFirst(".icon-c--$index > .db-tooltip > div:nth-child(1) > div:nth-child(1) > div:nth-child(3)")
            val levelText = levelNode?.text().orEmpty()
            val itemLevel = Regex("(\\d{1,4})").find(levelText)?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: tooltip?.select("div")?.asSequence()
                    ?.map { it.text().trim() }
                    ?.firstOrNull { it.matches(Regex("(?:IL|ILVL|iLvl|Niveau d'objet)?\\s*\\d{2,4}", RegexOption.IGNORE_CASE)) }
                    ?.let { Regex("\\d{2,4}").find(it)?.value?.toIntOrNull() }

            val image = slotRoot.selectFirst("img")
            val icon = image?.let {
                it.absUrl("src").takeIf { url -> url.startsWith("http") }
                    ?: it.absUrl("data-src").takeIf { url -> url.startsWith("http") }
            }
            LodestoneGear(slot, name, itemLevel, icon)
        }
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
