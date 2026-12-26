package fr.eorzeacompanion

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.jsoup.Jsoup
import java.net.URLEncoder

data class LodestoneCharacter(
    val id: String,
    val name: String,
    val world: String,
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
    val avatar: String?,
    val banner: String?,
    val description: String,
    val profileUrl: String,
    val jobs: List<LodestoneJob> = emptyList(),
    val gear: List<LodestoneGear> = emptyList(),
    val freeCompany: String? = null,
    val activeJob: String? = null,
    val activeLevel: Int? = null,
    val grandCompany: String? = null
) {
    val averageItemLevel: Int?
        get() {
            val levels = gear.mapNotNull { it.itemLevel }.filter { it > 0 }
            return if (levels.isEmpty()) null else levels.average().toInt()
        }
}

data class LodestoneNews(
    val title: String,
    val url: String,
    val date: String,
    val summary: String
)

object LodestoneRepository {
    private const val BASE = "https://eu.finalfantasyxiv.com"
    private const val NEWS = "https://lodestonenews.com/news/topics?locale=fr&limit=20"
    private const val AGENT = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/131.0 Mobile Safari/537.36"

    private fun connect(url: String) = Jsoup.connect(url)
        .userAgent(AGENT)
        .header("Accept-Language", "fr-FR,fr;q=0.9,en;q=0.8")
        .timeout(25000)

    suspend fun searchCharacters(name: String, world: String): List<LodestoneCharacter> = withContext(Dispatchers.IO) {
        val query = URLEncoder.encode(name.trim(), "UTF-8")
        val server = URLEncoder.encode(world.trim(), "UTF-8")
        val doc = connect("$BASE/lodestone/character/?q=$query&worldname=$server&search_type=character").get()
        val found = LinkedHashMap<String, LodestoneCharacter>()
        doc.select("a[href*=/lodestone/character/]").forEach { link ->
            val href = link.absUrl("href").substringBefore("?")
            val match = Regex("/lodestone/character/(\\d+)/?").find(href) ?: return@forEach
            val id = match.groupValues[1]
            val nameNode = link.selectFirst(".entry__name, .character__name, .name")
            val text = (nameNode?.text() ?: link.text()).trim().ifBlank { link.attr("title") }
            if (text.isNotBlank() && !found.containsKey(id)) {
                val image = link.selectFirst("img")?.absUrl("src")
                found[id] = LodestoneCharacter(id, text, world, image, "$BASE/lodestone/character/$id/")
            }
        }
        found.values.take(20)
    }

    suspend fun loadProfile(character: LodestoneCharacter): LodestoneProfile = withContext(Dispatchers.IO) {
        val doc = connect(character.profileUrl).get()
        val name = doc.selectFirst(".frame__chara__name")?.text()
            ?: doc.selectFirst("meta[property=og:title]")?.attr("content")?.substringBefore(" |")
            ?: doc.selectFirst("h1")?.text()
            ?: character.name
        val avatar = doc.selectFirst(".frame__chara__face img")?.absUrl("src")
            ?: doc.selectFirst("meta[property=og:image]")?.attr("content")
            ?: character.avatar
        val portrait = doc.selectFirst(".js__image_popup img")?.absUrl("src") ?: avatar
        val worldText = doc.selectFirst("p.frame__chara__world")?.text().orEmpty()
        val world = Regex("^(.+?)\\s+\\[")
            .find(worldText)?.groupValues?.getOrNull(1)?.trim() ?: character.world
        val description = doc.selectFirst(".character__selfintroduction")?.text()
            ?: doc.selectFirst("meta[name=description]")?.attr("content").orEmpty()
        val freeCompany = doc.selectFirst(".character__freecompany__name h4 a")?.text()?.trim()?.takeIf { it.isNotBlank() }
        val grandCompany = doc.select("div.character-block").firstOrNull { it.text().contains("/") }?.text()?.trim()
        val activeJob = doc.selectFirst(".character__class__data")?.text()?.replace(Regex("\\s+"), " ")?.trim()
        val activeLevel = Regex("LEVEL\\s+(\\d+)", RegexOption.IGNORE_CASE).find(activeJob.orEmpty())?.groupValues?.getOrNull(1)?.toIntOrNull()
        val jobs = loadJobs(character.profileUrl)
        val gear = parseGear(doc)
        LodestoneProfile(
            id = character.id,
            name = name.trim(),
            world = world,
            avatar = avatar,
            banner = portrait,
            description = description.trim(),
            profileUrl = character.profileUrl,
            jobs = jobs,
            gear = gear,
            freeCompany = freeCompany,
            activeJob = activeJob?.replace(Regex("LEVEL.*", RegexOption.IGNORE_CASE), "")?.trim()?.takeIf { it.isNotBlank() },
            activeLevel = activeLevel,
            grandCompany = grandCompany
        )
    }

    private suspend fun loadJobs(profileUrl: String): List<LodestoneJob> = withContext(Dispatchers.IO) {
        val url = profileUrl.trimEnd('/') + "/class_job/"
        val doc = runCatching { connect(url).get() }.getOrNull() ?: return@withContext emptyList()
        val results = LinkedHashMap<String, LodestoneJob>()
        val rows = doc.select(".character__job li, .character__job__list li, li.character__job")
        rows.forEach { row ->
            val rowText = row.text().replace(Regex("\\s+"), " ").trim()
            val level = row.select("div").getOrNull(1)?.text()?.trim()?.toIntOrNull()
                ?: Regex("(?:NIVEAU|LEVEL)\\s*(\\d+)", RegexOption.IGNORE_CASE).find(rowText)?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: Regex("\\b(\\d{1,3})\\b").find(rowText)?.groupValues?.getOrNull(1)?.toIntOrNull()
            val icon = row.selectFirst("img")?.absUrl("src")
            val name = row.selectFirst("[class*=name], a")?.text()?.trim()
                ?: row.selectFirst("img")?.attr("alt")?.takeIf { it.isNotBlank() }
                ?: rowText.replace(Regex("\\b\\d{1,3}\\b"), "").trim()
            if (!name.isNullOrBlank() && level != null && level in 1..100) {
                results[name] = LodestoneJob(name, level, icon)
            }
        }
        results.values.toList()
    }

    private fun parseGear(doc: org.jsoup.nodes.Document): List<LodestoneGear> {
        val slots = listOf(
            "Arme principale", "Arme secondaire", "Tête", "Torse", "Mains", "Taille",
            "Jambes", "Pieds", "Boucles d'oreilles", "Collier", "Bracelet", "Bague 1", "Bague 2"
        )
        return slots.mapIndexedNotNull { index, slot ->
            val node = doc.selectFirst(".icon-c--$index") ?: return@mapIndexedNotNull null
            val tooltip = node.selectFirst(".db-tooltip") ?: node
            val itemName = tooltip.selectFirst("h2")?.text()?.trim()
                ?: tooltip.selectFirst("[class*=name]")?.text()?.trim()
            val tooltipText = tooltip.text()
            val ilvl = Regex("(?:IL|Item Level|Item Level:)\\s*(\\d+)", RegexOption.IGNORE_CASE)
                .find(tooltipText)?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: Regex("\\b(\\d{2,3})\\b").find(tooltipText)?.groupValues?.getOrNull(1)?.toIntOrNull()
            val icon = node.selectFirst("img")?.absUrl("src")
            if (itemName.isNullOrBlank()) null else LodestoneGear(slot, itemName, ilvl, icon)
        }
    }

    suspend fun loadNews(): List<LodestoneNews> = withContext(Dispatchers.IO) {
        val body = connect(NEWS).ignoreContentType(true).execute().body()
        val array = runCatching { JSONArray(body) }.getOrElse {
            val root = org.json.JSONObject(body)
            root.optJSONArray("topics") ?: root.optJSONArray("results") ?: JSONArray()
        }
        (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val title = item.optString("title").ifBlank { item.optString("name") }
            val rawUrl = item.optString("url")
            if (title.isBlank() || rawUrl.isBlank()) return@mapNotNull null
            val url = if (rawUrl.startsWith("http")) rawUrl else "$BASE$rawUrl"
            LodestoneNews(title, url.replace("http://", "https://"),
                item.optString("date").ifBlank { item.optString("published_at") },
                item.optString("description").ifBlank { item.optString("summary") })
        }
    }
}
