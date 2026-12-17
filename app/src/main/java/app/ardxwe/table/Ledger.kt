package app.ardxwe.table

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlinx.serialization.Serializable

fun String.key() = trim().lowercase()
fun Long.amount() = String.format(Locale.US, "%,d", this)
fun Long.signed() = if (this > 0) "+${amount()}" else amount().replace('-', '−')
fun newId() = UUID.randomUUID().toString()

@Serializable
data class Player(
    val id: String = newId(),
    val name: String,
    val buyIns: Long = 1,
    val left: Long? = null,
    val avatar: String? = null
) {
    fun net(unit: Long) = left?.minus(buyIns * unit)
}

@Serializable
data class ResultRow(val name: String, val buyIns: Long, val left: Long, val net: Long)

@Serializable
data class Game(
    val id: String,
    val title: String = "",
    val playedAt: String,
    val oneBuyIn: Long,
    val players: List<ResultRow>
) {
    fun date(): String = runCatching {
        Instant.parse(playedAt).atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("MMM d, yyyy · HH:mm", Locale.US))
    }.getOrDefault(playedAt)

    fun valid() = id.isNotBlank() && oneBuyIn > 0 && players.isNotEmpty() &&
        runCatching { Instant.parse(playedAt) }.isSuccess &&
        players.all { it.name.isNotBlank() && it.buyIns >= 0 && it.left >= 0 }
}

@Serializable
data class Table(
    val oneBuyIn: Long = 200,
    val players: List<Player> = emptyList(),
    val gameId: String = newId(),
    val playedAt: String? = null,
    val title: String = ""
) {
    val ready get() = oneBuyIn > 0 && players.isNotEmpty() && players.all { it.left != null && it.name.isNotBlank() }
    val units get() = players.sumOf { it.buyIns }
    val total get() = units * oneBuyIn
    val left get() = players.sumOf { it.left ?: 0L }
    val balance get() = left - total

    fun record(): Game {
        require(ready)
        val rows = players.groupBy { it.name.key() }.values.map { seats ->
            val chips = seats.sumOf { requireNotNull(it.left) }
            val buys = seats.sumOf { it.buyIns }
            ResultRow(seats.first().name.trim(), buys, chips, chips - buys * oneBuyIn)
        }
        return Game(gameId, title.trim(), playedAt ?: Instant.now().toString(), oneBuyIn, rows)
    }

    fun next() = Table(oneBuyIn, players.map { it.copy(buyIns = 1, left = null) })
}

data class Rank(val name: String, val games: Int, val net: Long)

@Serializable
data class Club(
    val id: String = "",
    val name: String,
    val games: List<Game> = emptyList(),
    val avatars: Map<String, String> = emptyMap()
) {
    fun ranks(): List<Rank> {
        val totals = linkedMapOf<String, Rank>()
        games.forEach { game ->
            val seen = mutableSetOf<String>()
            game.players.forEach { row ->
                val key = row.name.key()
                val old = totals[key] ?: Rank(row.name.trim(), 0, 0)
                totals[key] = old.copy(net = old.net + row.net, games = old.games + if (seen.add(key)) 1 else 0)
            }
        }
        return totals.values.sortedWith(compareByDescending<Rank> { it.net }.thenBy { it.name.key() })
    }
}

internal const val QUICK_PICK_COUNT = 6

// Count each player once per game, keeping the latest spelling of their name.
internal fun Club.playerSuggestions(): List<String> {
    val names = linkedMapOf<String, String>()
    val frequency = mutableMapOf<String, Int>()
    games.sortedByDescending { runCatching { Instant.parse(it.playedAt) }.getOrNull() }
        .forEachIndexed { index, game ->
            val seen = mutableSetOf<String>()
            for (row in game.players) {
                val key = row.name.key()
                if (key.isEmpty() || !seen.add(key)) continue
                names.putIfAbsent(key, row.name.trim())
                if (index < 10) frequency[key] = (frequency[key] ?: 0) + 1
            }
        }
    // Stable sorting breaks ties by most recent appearance.
    return names.keys.sortedByDescending { frequency[it] ?: 0 }.map { names.getValue(it) }
}

internal fun visiblePlayers(available: List<String>, query: String, expanded: Boolean): List<String> =
    when {
        query.isNotBlank() -> available.filter { it.contains(query.trim(), ignoreCase = true) }
        expanded -> available
        else -> available.take(QUICK_PICK_COUNT)
    }
