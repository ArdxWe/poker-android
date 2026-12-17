package app.ardxwe.table

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.SecureRandom
import java.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*

const val LIVE = "https://ardxwe-table.netlify.app"
val codec = Json { ignoreUnknownKeys = true; encodeDefaults = true }
private val shareId = Regex("[a-zA-Z0-9_-]{16}")
private val jpeg = Regex("data:image/jpeg;base64,[a-zA-Z0-9+/]+={0,2}")
fun validPhoto(data: String) = data.length <= 48000 && jpeg.matches(data)

fun server(input: String): String {
    val base = input.trim().trimEnd('/').removeSuffix("/api/club").ifEmpty { LIVE }
    val uri = URI(base)
    require(uri.scheme in listOf("https", "http") && uri.host != null && uri.userInfo == null &&
        uri.rawQuery == null && uri.fragment == null && uri.path.isNullOrEmpty())
    return base
}

@Serializable
data class Login(val token: String, val club: Club, val issued: String? = null)

data class Snapshot(val club: Club, val single: Boolean)

class Refused(val reason: String) : Exception(reason)

// Clipboard detection is stricter than the manual paste flow. Never follow arbitrary URLs.
internal fun clipboardShare(text: String, origin: String): String? {
    if (text.length > 65000) return null
    val link = text.trim()
    val prefix = "$origin/#"
    if (!link.startsWith(prefix)) return null
    val fragment = link.substring(prefix.length)
    val value = fragment.substringAfter('=', "")
    return when (fragment.substringBefore('=')) {
        "cs", "s" -> link.takeIf { shareId.matches(value) }
        "c", "g" -> {
            val limit = if (fragment.startsWith("c=")) 60000 else 12000
            link.takeIf { value.length in 1..limit && value.length % 4 != 1 &&
                value.startsWith("ey") && value.all { c ->
                    c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9' || c == '-' || c == '_'
                } }
        }
        else -> null
    }
}

class Api(val origin: String) {
    private suspend fun post(op: String, token: String? = null, fields: JsonObjectBuilder.() -> Unit = {}) =
        withContext(Dispatchers.IO) {
            val body = buildJsonObject {
                put("op", op)
                if (token != null) put("token", token)
                fields()
            }
            val connection = URL("$origin/api/club").openConnection() as HttpURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.requestMethod = "POST"
                connection.connectTimeout = 10000
                connection.readTimeout = 15000
                connection.setRequestProperty("Content-Type", "application/json")
                connection.doOutput = true
                connection.outputStream.use { it.write(body.toString().toByteArray()) }
                if (connection.responseCode != 200) throw IOException("HTTP ${connection.responseCode}")
                val reply = connection.inputStream.bufferedReader().use { codec.parseToJsonElement(it.readText()).jsonObject }
                if (reply["ok"]?.jsonPrimitive?.booleanOrNull != true)
                    throw Refused(reply["reason"]?.jsonPrimitive?.content ?: "failed")
                reply
            } finally {
                connection.disconnect()
            }
        }

    private fun JsonObject.login(): Login = codec.decodeFromJsonElement<Login>(this).also {
        require(it.token.isNotEmpty() && it.club.id.isNotEmpty())
    }

    suspend fun join(password: String) = post("open") { put("readPassword", password.trim()) }.login()

    suspend fun create(name: String, games: List<Game>): Login {
        val random = SecureRandom()
        repeat(5) {
            val password = random.nextInt(1000000).toString().padStart(6, '0')
            try {
                return post("create") {
                    put("name", name.trim())
                    put("readPassword", password)
                    put("writePassword", password)
                    put("games", codec.encodeToJsonElement(games))
                }.login().copy(issued = password)
            } catch (e: Refused) {
                if (e.reason !in listOf("read", "write")) throw e
            }
        }
        throw Refused("failed")
    }

    suspend fun refresh(login: Login, first: Boolean) =
        post(if (first) "restore" else "refresh", login.token).login().copy(issued = login.issued)

    suspend fun save(token: String, game: Game) = post("save", token) {
        put("writePassword", "")
        put("game", codec.encodeToJsonElement(game))
    }.login()

    suspend fun remove(token: String, id: String) = post("delete", token) {
        put("writePassword", "")
        put("gameId", id)
    }.login()

    suspend fun avatar(token: String, name: String, image: String) = post("setAvatar", token) {
        put("name", name.trim())
        put("image", image)
    }.login()

    suspend fun share(login: Login?, club: Club, game: Game?): String {
        if (login != null) {
            try {
                val reply = post(if (game == null) "shareClub" else "shareGame", login.token) {
                    if (game != null) put("gameId", game.id)
                }
                val id = reply["shareId"]?.jsonPrimitive?.content.orEmpty()
                if (shareId.matches(id)) return origin + "/#" + (if (game == null) "cs=" else "s=") + id
            } catch (_: IOException) {
                // Offline snapshots are still readable without a session.
            } catch (_: Refused) {
                // Older servers may not support short links.
            }
        }
        return inlineLink(origin, club, game)
    }

    suspend fun read(text: String): Snapshot {
        val hash = text.trim().substringAfter('#').takeWhile { !it.isWhitespace() }
        val params = hash.split('&').associate { it.substringBefore('=') to it.substringAfter('=') }
        val key = listOf("cs", "c", "s", "g").first { it in params }
        val value = params.getValue(key)
        val single = !key.startsWith("c")
        val data = if (key.endsWith("s")) {
            require(shareId.matches(value))
            post(if (single) "readGameShare" else "readClubShare") { put("shareId", value) }
        } else {
            require(value.length <= if (single) 12000 else 60000)
            codec.parseToJsonElement(Base64.getUrlDecoder().decode(value).decodeToString())
        }
        val obj = data as? JsonObject
        val name = obj?.get("clubName")?.jsonPrimitive?.contentOrNull ?: "Shared club"
        val games = if (single) listOf(codec.decodeFromJsonElement<Game>(obj?.get("game") ?: data))
            else codec.decodeFromJsonElement<List<Game>>(obj?.get("games") ?: data)
        require(games.isNotEmpty() && games.all { it.valid() })
        val avatars = obj?.get("avatars")?.jsonObject?.mapValues { it.value.jsonPrimitive.content }
            ?.filterValues(::validPhoto).orEmpty()
        return Snapshot(Club(name = name, games = games, avatars = avatars), single)
    }
}

fun inlineLink(origin: String, club: Club, game: Game?): String {
    val games = game?.let { listOf(it) } ?: club.games
    val names = games.flatMap { it.players }.map { it.name.key() }.toSet()
    val photos = club.avatars.filter { (key, value) -> key in names && validPhoto(value) }
    val limit = if (game == null) 60000 else 12000
    fun encode(includePhotos: Boolean): String {
        val body = buildJsonObject {
            if (game == null) put("games", codec.encodeToJsonElement(games))
            else codec.encodeToJsonElement(game).jsonObject.forEach { (key, value) -> put(key, value) }
            put("clubName", club.name)
            if (includePhotos && photos.isNotEmpty()) put("avatars", codec.encodeToJsonElement(photos))
        }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(body.toString().toByteArray())
    }
    val data = encode(true).takeIf { it.length <= limit } ?: encode(false)
    require(data.length <= limit)
    return origin + "/#" + (if (game == null) "c=" else "g=") + data
}
