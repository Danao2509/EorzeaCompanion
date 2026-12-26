package fr.eorzeacompanion

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import java.net.URLEncoder

data class LodestoneCharacter(
    val id: String,
    val name: String,
    val world: String,
    val avatar: String?,
    val profileUrl: String
)

data class LodestoneProfile(
    val id: String,
    val name: String,
    val world: String,
    val avatar: String?,
    val banner: String?,
    val description: String,
    val profileUrl: String
)

data class LodestoneNews(
    val title: String,
    val url: String,
    val date: String,
    val summary: String
)

object LodestoneRepository {
    private const val BASE = "https://eu.finalfantasyxiv.com"
    private const val NEWS = "https://lodestonenews.com/news/topics?locale=fr&limit=20"

    suspend fun searchCharacters(name: String, world: String): List<LodestoneCharacter> = withContext(Dispatchers.IO) {
        val query = URLEncoder.encode(name.trim(), "UTF-8")
        val server = URLEncoder.encode(world.trim(), "UTF-8")
        val doc = Jsoup.connect("$BASE/lodestone/character/?q=$query&worldname=$server&search_type=character")
            .userAgent("Mozilla/5.0 (Android) EorzeaCompanion/0.1")
            .timeout(20000)
            .get()
        val found = LinkedHashMap<String, LodestoneCharacter>()
        doc.select("a[href*=/lodestone/character/]").forEach { link ->
            val href = link.absUrl("href").substringBefore("?")
            val match = Regex("/lodestone/character/(\\d+)/?").find(href) ?: return@forEach
            val id = match.groupValues[1]
            val text = link.text().trim().ifBlank { link.attr("title") }
            if (text.isNotBlank() && !found.containsKey(id)) {
                val image = link.selectFirst("img")?.absUrl("src")
                val parts = text.split(Regex("\\s+"))
                val displayName = parts.take(2).joinToString(" ").ifBlank { text }
                val displayWorld = parts.firstOrNull { it.equals(world, true) } ?: world
                found[id] = LodestoneCharacter(id, displayName, displayWorld, image, "$BASE/lodestone/character/$id/")
            }
        }
        found.values.take(20)
    }

    suspend fun loadProfile(character: LodestoneCharacter): LodestoneProfile = withContext(Dispatchers.IO) {
        val doc = Jsoup.connect(character.profileUrl)
            .userAgent("Mozilla/5.0 (Android) EorzeaCompanion/0.1")
            .timeout(20000)
            .get()
        val title = doc.selectFirst("meta[property=og:title]")?.attr("content")
            ?: doc.selectFirst("h1")?.text()
            ?: character.name
        val avatar = doc.selectFirst("meta[property=og:image]")?.attr("content")
            ?: doc.selectFirst("img[src*=character]")?.absUrl("src")
            ?: character.avatar
        val description = doc.selectFirst("meta[name=description]")?.attr("content")
            ?: doc.body().text().take(350)
        val world = doc.body().text().let { body ->
            Regex("(Ragnarok|Moogle|Cerberus|Louisoix|Spriggan|Omega|Alpha|Odin|Shiva|Phoenix|Twintania|Zodiark|Lich|Sagittarius|Phantom)")
                .find(body)?.value ?: character.world
        }
        LodestoneProfile(character.id, title.substringBefore(" |"), world, avatar, avatar, description, character.profileUrl)
    }

    suspend fun loadNews(): List<LodestoneNews> = withContext(Dispatchers.IO) {
        val body = Jsoup.connect(NEWS).ignoreContentType(true)
            .userAgent("Mozilla/5.0 EorzeaCompanion/0.1")
            .timeout(20000).execute().body()
        val array = JSONArray(body)
        (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val title = item.optString("title").ifBlank { item.optString("name") }
            val url = item.optString("url")
            if (title.isBlank() || url.isBlank()) return@mapNotNull null
            LodestoneNews(
                title = title,
                url = url.replace("http://", "https://"),
                date = item.optString("date").ifBlank { item.optString("published_at") },
                summary = item.optString("description").ifBlank { item.optString("summary") }
            )
        }
    }
}
