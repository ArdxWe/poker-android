package app.ardxwe.table

import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import java.util.Base64
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class ClubTest {
    private val table = Table(players = listOf(
        Player(name = "Alex", buyIns = 2, left = 100),
        Player(name = "Sam", left = 500)
    ), playedAt = "2026-11-08T12:00:00.000Z")
    private val game = table.record()
    private val image = "data:image/jpeg;base64,/9j/AAA="
    private val club = Club("account", "Friday", listOf(game), mapOf("alex" to image, "other" to image))

    @Test fun onlyRecognizeCompleteClubLinksOnTheConfiguredServer() {
        val id = "0123456789ABC_DE"
        val links = listOf("$LIVE/#s=$id", "$LIVE/#cs=$id", inlineLink(LIVE, club, game), inlineLink(LIVE, club, null))
        for (link in links) {
            assertEquals(link, clipboardShare("  $link\n", LIVE))
            assertNull(clipboardShare(link, "https://other.example"))
            assertNull(clipboardShare("Look $link", LIVE))
            assertNull(clipboardShare("$link&next=1", LIVE))
        }
        for (text in listOf("123456", LIVE, "$LIVE.other/#s=$id", "$LIVE/#s=bad", "#s=$id",
            "$LIVE/#g=bad", "$LIVE/#c=", "$LIVE/#g=ey" + "a".repeat(12000))) {
            assertNull(clipboardShare(text, LIVE))
        }
    }

    @Test fun suggestionsUseRecentAttendanceAndSearchBeyondSix() {
        val games = (0..11).map { i ->
            val names = when (i) {
                0, 1 -> listOf("Old")
                10 -> listOf("Sam", "Alex")
                11 -> listOf("Mia", "mia", "SAM")
                else -> listOf("P$i")
            }
            game.copy(playedAt = java.time.Instant.ofEpochSecond(i.toLong()).toString(),
                players = names.map { ResultRow(it, 1, 200, 0) })
        }
        val names = club.copy(games = games).playerSuggestions()
        assertEquals(listOf("SAM", "Mia", "Alex"), names.take(3))
        assertEquals("Old", names.last())
        assertEquals(6, visiblePlayers(names, "", false).size)
        assertEquals(names, visiblePlayers(names, "", true))
        assertEquals(listOf("Old"), visiblePlayers(names, " OL ", false))
        assertTrue(visiblePlayers(names, "missing", true).isEmpty())
    }

    @Test fun balancesAndStandings() {
        assertEquals(0L, table.balance)
        assertEquals(600L, table.total)
        assertEquals(300L, club.ranks().first().net)
        assertEquals("Sam", club.ranks().first().name)
        assertEquals(-300L, game.players.first().net)
    }

    @Test fun allStacksAreRequiredButZeroIsValid() {
        assertFalse(Table().ready)
        assertFalse(table.copy(oneBuyIn = 0).ready)
        assertFalse(table.copy(players = table.players + Player(name = "Kim")).ready)
        assertFalse(table.copy(players = listOf(Player(name = " ", left = 0))).ready)
        val next = Table(players = listOf(Player(name = "Kim", left = 0)))
        assertTrue(next.ready)
        assertEquals(-200L, next.balance)
    }

    @Test fun namesAreFoldedPerGame() {
        val grouped = table.copy(players = table.players + Player(name = " alex ", left = 300)).record()
        assertEquals(2, grouped.players.size)
        assertEquals(3L, grouped.players.first().buyIns)
        assertEquals(-200L, grouped.players.first().net)
        val duplicate = game.copy(players = game.players + game.players.first())
        assertEquals(1, club.copy(games = listOf(duplicate)).ranks().last().games)
    }

    @Test fun retryIdentitySurvivesDiskRoundTrip() {
        val restored = codec.decodeFromString<Table>(codec.encodeToString(table))
        assertEquals(game, restored.record())
        val next = restored.next()
        assertNotEquals(restored.gameId, next.gameId)
        assertTrue(next.players.all { it.buyIns == 1L && it.left == null })
        assertFalse(next.ready)
    }

    @Test fun acceptsLegacyDraftAndApiFields() {
        val old = codec.decodeFromString<Table>("""{"oneBuyIn":100,"players":[{"id":"a","name":"Sam","buyIns":1,"left":null}]}""")
        assertFalse(old.ready)
        assertTrue(old.gameId.isNotEmpty())
        val reply = """{"ok":true,"token":"secret","club":{"id":"hash","name":"Friends","readHash":"hash","games":[]}}"""
        assertEquals("hash", codec.decodeFromString<Login>(reply).club.id)
    }

    @Test fun inlineLinksAreReadOnlyAndFilterPhotos() = runBlocking {
        val api = Api(LIVE)
        for (selected in listOf(game, null)) {
            val url = inlineLink(LIVE, club, selected)
            val snapshot = api.read("See $url now")
            assertEquals(listOf(game), snapshot.club.games)
            assertEquals(mapOf("alex" to image), snapshot.club.avatars)
            assertEquals(selected != null, snapshot.single)
            val body = Base64.getUrlDecoder().decode(url.substringAfter('=')).decodeToString()
            assertFalse(body.contains("account"))
            assertFalse(body.contains("token"))
        }
        val old = Base64.getUrlEncoder().withoutPadding().encodeToString(codec.encodeToString(club.games).toByteArray())
        assertEquals(club.games, api.read("#c=$old").club.games)
    }

    @Test fun largePhotosFallBackToScores() = runBlocking {
        val big = club.copy(avatars = mapOf("alex" to "data:image/jpeg;base64," + "A".repeat(35000)))
        val shared = Api(LIVE).read(inlineLink(LIVE, big, game))
        assertTrue(shared.club.avatars.isEmpty())
        assertEquals(game, shared.club.games.single())
    }

    @Test fun shortLinksAndWritesUseTheWebContract() = runBlocking {
        val server = MockWebServer()
        val requests = mutableListOf<JsonObject>()
        val id = "abcdefghijklmnop"
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(incoming: RecordedRequest): MockResponse {
                if (incoming.path != "/api/club" || incoming.method != "POST") return MockResponse().setResponseCode(404)
                val request = codec.parseToJsonElement(incoming.body.readUtf8()).jsonObject
                requests.add(request)
                val body = when (request["op"]?.jsonPrimitive?.content) {
                    "shareGame", "shareClub" -> """{"ok":true,"shareId":"$id"}"""
                    "readGameShare" -> """{"ok":true,"game":${codec.encodeToString(game)},"clubName":"Friday"}"""
                    "readClubShare" -> """{"ok":true,"games":${codec.encodeToString(club.games)},"clubName":"Friday"}"""
                    else -> """{"ok":true,"token":"abc","club":${codec.encodeToString(club)}}"""
                }
                return MockResponse().setBody(body)
            }
        }
        server.start()
        try {
            val api = Api("http://127.0.0.1:${server.port}")
            val login = api.create("Friday", listOf(game))
            assertTrue(login.issued!!.matches(Regex("[0-9]{6}")))
            assertEquals(requests.first()["readPassword"], requests.first()["writePassword"])
            assertEquals(1, requests.first()["games"]!!.jsonArray.size)
            api.join("001234")
            assertEquals("001234", requests.last()["readPassword"]!!.jsonPrimitive.content)
            api.refresh(login, true)
            api.save(login.token, game)
            assertEquals(game.id, requests.last()["game"]!!.jsonObject["id"]!!.jsonPrimitive.content)
            api.avatar(login.token, "Alex", image)
            for (selected in listOf(game, null)) {
                val url = api.share(login, club, selected)
                assertTrue(url.endsWith(if (selected == null) "#cs=$id" else "#s=$id"))
                assertEquals("abc", requests.last()["token"]!!.jsonPrimitive.content)
                assertEquals(game, api.read(url).club.games.single())
                assertFalse(requests.last().containsKey("token"))
            }
            api.remove(login.token, game.id)
            assertEquals(game.id, requests.last()["gameId"]!!.jsonPrimitive.content)
        } finally { server.shutdown() }
    }
}
