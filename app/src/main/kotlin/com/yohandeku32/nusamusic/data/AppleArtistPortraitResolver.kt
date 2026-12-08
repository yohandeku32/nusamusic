package com.yohandeku32.nusamusic.data

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import java.text.Normalizer
import java.util.Locale

internal fun buildAppleMusicPortraitUrl(name: String): String? = buildAppleArtistCatalogUrl(name, "us")

private fun buildAppleArtistCatalogUrl(name: String, storefront: String): String? {
    val artist = ArtistNameUtils.firstArtist(name).trim()
    if (artist.length !in 2..100 || artist.lowercase(Locale.ROOT) in
        setOf("unknown artist", "artis tidak dikenal", "<unknown>")) return null
    return "https://itunes.apple.com/search?entity=musicArtist&media=music&attribute=artistTerm" +
        "&limit=10&country=${storefront.uppercase(Locale.ROOT)}&term=" + URLEncoder.encode(artist, "UTF-8")
}

private fun portraitMatchName(name: String): String = Normalizer.normalize(name, Normalizer.Form.NFKC)
    .lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

internal data class PortraitHttpResponse(val status: Int, val bytes: ByteArray, val contentType: String = "")

internal fun appleArtistPage(catalog: String, artist: String, storefront: String = "us"): String? {
    val results = JSONObject(catalog).getJSONArray("results")
    val target = portraitMatchName(ArtistNameUtils.firstArtist(artist))
    if (target.isBlank()) return null
    for (i in 0 until results.length()) {
        val result = results.optJSONObject(i) ?: continue
        if (result.optString("wrapperType") != "artist" ||
            portraitMatchName(result.optString("artistName")) != target) continue
        val id = result.optLong("artistId")
        if (id <= 0) continue
        val link = runCatching { URI(result.optString("artistLinkUrl")) }.getOrNull()
        if (link?.scheme == "https" && link.host == "music.apple.com" &&
            link.rawUserInfo == null && link.port in listOf(-1, 443) &&
            link.path.matches(Regex("/[a-z]{2}/artist/[^/]+/$id"))) {
            return "https://music.apple.com${link.rawPath}"
        }
        return "https://music.apple.com/$storefront/artist/$id"
    }
    return null
}

internal fun isApplePortraitResource(value: String): Boolean = runCatching {
    val uri = URI(value)
    uri.scheme == "https" && uri.rawUserInfo == null && uri.port in listOf(-1, 443) &&
        (uri.host == "itunes.apple.com" || uri.host == "music.apple.com" ||
            uri.host?.endsWith(".mzstatic.com") == true)
}.getOrDefault(false)

internal fun applePortraitImage(value: String): String? {
    if (!isApplePortraitResource(value)) return null
    val uri = URI(value)
    if (uri.host?.endsWith(".mzstatic.com") != true || !uri.path.startsWith("/image/")) return null
    val path = uri.rawPath.replace(Regex("/\\d+x\\d+[^/]*$"), "/600x600bb.jpg")
    return "https://${uri.host}$path"
}

internal fun appleArtistImageFromPage(html: String, artist: String): String? {
    val target = portraitMatchName(ArtistNameUtils.firstArtist(artist))
    val scripts = Regex("""<script\b[^>]*type=["']application/ld\+json["'][^>]*>(.*?)</script>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    for (match in scripts.findAll(html)) {
        val data = runCatching { JSONObject(match.groupValues[1]) }.getOrNull() ?: continue
        if (data.optString("@type") !in setOf("MusicGroup", "Person") ||
            portraitMatchName(data.optString("name")) != target) continue
        return applePortraitImage(data.optString("image"))
    }
    return null
}

internal suspend fun resolveAppleArtistPortrait(
    name: String,
    request: suspend (String) -> PortraitHttpResponse
): String? {
    val (page, html) = fetchAppleArtistPage(name, "us", request) ?: return null
    if (!html.contains("application/ld+json", ignoreCase = true)) {
        throw IOException("Artist metadata unavailable at $page")
    }
    return appleArtistImageFromPage(html, name)
}

internal fun appleArtistWordmarkStorefront(locale: Locale = Locale.getDefault()): String =
    if (locale.language == "id") "id" else
        locale.country.lowercase(Locale.ROOT).takeIf { it.matches(Regex("[a-z]{2}")) } ?: "us"

internal suspend fun resolveAppleArtistWordmark(
    name: String,
    storefront: String = appleArtistWordmarkStorefront(),
    request: suspend (String) -> PortraitHttpResponse = ::requestAppleArtistResource
): Pair<String, String>? {
    for (region in listOf(storefront, "us").distinct()) {
        val (page, html) = fetchAppleArtistPage(name, region, request) ?: continue
        val artistId = URI(page).path.substringAfterLast('/')
        val image = appleArtistWordmarkFromServerData(html, artistId) ?: appleArtistWordmarkFromPage(html)
        if (image != null) return page to image
    }
    return null
}

private suspend fun fetchAppleArtistPage(
    name: String,
    storefront: String,
    request: suspend (String) -> PortraitHttpResponse
): Pair<String, String>? {
    val search = buildAppleArtistCatalogUrl(name, storefront) ?: return null
    currentCoroutineContext().ensureActive()
    val catalog = request(search)
    if (catalog.status != 200) throw IOException("Artist catalog unavailable: ${catalog.status}")
    val page = appleArtistPage(catalog.bytes.toString(Charsets.UTF_8), name, storefront) ?: return null
    currentCoroutineContext().ensureActive()
    val response = request(page)
    if (response.status == 404) return null
    if (response.status != 200) throw IOException("Artist page unavailable: ${response.status}")
    currentCoroutineContext().ensureActive()
    return page to response.bytes.toString(Charsets.UTF_8)
}

private val appleArtistServerData = Regex(
    """<script\b[^>]*\bid=["']serialized-server-data["'][^>]*>(.*?)</script\s*>""",
    setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
)

internal fun appleArtistWordmarkFromServerData(html: String, artistId: String): String? {
    val artist = appleMusicServerData(html).orEmpty().asSequence()
        .flatMap { it.optJSONArray("data").objects() }
        .flatMap { it.optJSONObject("data")?.optJSONArray("sections").objects() }
        .filter { it.optString("itemKind") == "artistDetailHeader" }
        .flatMap { it.optJSONArray("items").objects() }
        .firstOrNull { it.optString("id") == artistId } ?: return null
    val logo = artist.optJSONObject("artistLogo") ?: return null
    val template = logo.optJSONObject("dictionary")?.optString("url") ?: return null
    if (!template.contains("{w}x{h}{c}.{f}")) return null
    // Use the 2x WebP rendition from Apple's artist header to preserve transparency.
    val crop = logo.optString("cropStyle", "bb").takeIf { it.matches(Regex("[a-z]{1,3}")) } ?: "bb"
    val image = template.replace("{w}x{h}{c}.{f}", "800x266${crop}.webp")
    return image.takeIf(::isAppleWordmarkImage)
}

internal fun appleMusicServerData(html: String): List<JSONObject>? {
    val serialized = appleArtistServerData.find(html)?.groupValues?.get(1) ?: return null
    return runCatching { listOf(JSONObject(serialized)) }.getOrNull()
        ?: runCatching { JSONArray(serialized).objects().toList() }.getOrNull()
}

internal fun JSONArray?.objects(): Sequence<JSONObject> =
    if (this == null) emptySequence() else (0 until length()).asSequence().mapNotNull { optJSONObject(it) }

private val artistLogoPicture = Regex(
    """<div\b[^>]*\bdata-testid=["']artist-expression-header-logo["'][^>]*>\s*<div\b[^>]*>\s*<picture\b[^>]*>(.*?)</picture\s*>""",
    setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
)
private val wordmarkImageUrl = Regex("""https://[^\s"'<> ,]+/\d+x\d+[^\s"'<> ,]*\.(?:webp|png)(?=\s|["',]|$)""")

internal fun appleArtistWordmarkFromPage(html: String): String? {
    val picture = artistLogoPicture.find(html)?.groupValues?.get(1) ?: return null
    return wordmarkImageUrl.findAll(picture).map { it.value }.firstOrNull(::isAppleWordmarkImage)
}

private fun isAppleWordmarkImage(value: String): Boolean {
    if (!isApplePortraitResource(value)) return false
    val uri = URI(value)
    return uri.host?.endsWith(".mzstatic.com") == true && uri.path.startsWith("/image/") &&
        (uri.path.endsWith(".webp") || uri.path.endsWith(".png"))
}
