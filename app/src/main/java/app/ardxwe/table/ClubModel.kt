package app.ardxwe.table

import android.app.Application
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.*

enum class Page { Loading, Join, Create, Password, Club, Table, Detail }

class ClubModel(app: Application) : AndroidViewModel(app) {
    private val storage = Storage(app)
    @OptIn(ExperimentalCoroutinesApi::class)
    private val disk = Dispatchers.IO.limitedParallelism(1)
    var page by mutableStateOf(Page.Loading)
        private set
    var origin by mutableStateOf(LIVE)
        private set
    var login by mutableStateOf<Login?>(null)
        private set
    var table by mutableStateOf(Table())
        private set
    var shared by mutableStateOf<Snapshot?>(null)
        private set
    var detail by mutableStateOf<Game?>(null)
        private set
    var message by mutableStateOf<String?>(null)
    var shareUrl by mutableStateOf<String?>(null)
    var incoming by mutableStateOf<String?>(null)
    var importing by mutableStateOf<Snapshot?>(null)
    var busy by mutableStateOf(false)
        private set
    var offline by mutableStateOf(false)
        private set
    val club get() = shared?.club ?: login?.club
    private var previous = Page.Join
    private var previousDetail: Game? = null
    private val api get() = Api(origin)

    init {
        viewModelScope.launch {
            try {
                withContext(disk) { storage.migrate() }
                origin = withContext(disk) { storage.server() }
                login = withContext(disk) { storage.login() }
                login?.let { table = withContext(disk) { storage.draft(origin, it.club.id) } }
            } catch (_: Exception) {
                message = "Could not load local data."
            }
            page = landing()
            refresh(first = true)
        }
    }

    private fun landing() = when {
        login?.issued != null -> Page.Password
        login != null -> Page.Club
        else -> Page.Join
    }

    fun go(destination: Page) {
        if (busy) return
        message = null
        page = destination
    }

    fun back() {
        if (busy) return
        message = null
        when {
            page == Page.Detail && shared?.single != true -> page = Page.Club
            shared != null -> {
                shared = null
                page = previous
                detail = previousDetail
            }
            page == Page.Create -> page = Page.Join
            else -> page = landing()
        }
    }

    private fun action(failure: String, operation: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = null
        viewModelScope.launch {
            try {
                operation()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Refused) {
                message = if (e.reason == "name") "That club name is already taken." else failure
            } catch (_: IOException) {
                message = "Connection failed. Please retry."
            } catch (_: Exception) {
                message = failure
            } finally {
                busy = false
            }
        }
    }

    private suspend fun activate(next: Login?, target: String = origin) {
        val draft = withContext(disk) {
            val restored = next?.let { storage.draft(target, it.club.id) } ?: Table()
            storage.save(target, next)
            restored
        }
        login = next
        origin = target
        table = draft
        offline = false
        importing = null
        detail = null
        page = landing()
    }

    fun refresh(first: Boolean = false) {
        val current = login ?: return
        if (busy || shared != null || (!first && page == Page.Password)) return
        viewModelScope.launch {
            try {
                val updated = api.refresh(current, first)
                if (login !== current || busy || shared != null) return@launch
                login = updated
                offline = false
                val host = origin
                withContext(disk) { storage.save(host, updated) }
            } catch (e: Refused) {
                if (login === current && !busy && shared == null && first && e.reason == "missing" && current.issued == null) {
                    action("Session expired.") { activate(null) }
                } else if (login === current) offline = true
            } catch (_: Exception) {
                if (login === current) offline = true
            }
        }
    }

    fun setServer(raw: String) = action("Enter a valid server address.") {
        val target = server(raw)
        if (target != origin) activate(null, target)
    }

    fun join(password: String) = action("No club for that password.") { activate(api.join(password)) }

    fun create(name: String) = action("Could not create this club.") {
        activate(api.create(name, importing?.club?.games.orEmpty()))
    }

    fun enter() = action("Could not save this account.") { activate(login?.copy(issued = null)) }

    fun edit(next: Table) {
        val id = login?.club?.id ?: return
        if (busy || shared != null) return
        table = next
        val host = origin
        viewModelScope.launch {
            try {
                withContext(disk) { storage.saveTable(host, id, next) }
            } catch (_: Exception) {
                message = "Could not save this draft on the device."
            }
        }
    }

    fun change(player: Player) = edit(table.copy(players = table.players.map {
        if (it.id == player.id) player else it
    }))

    fun add(name: String, image: String?) {
        if (name.isBlank() || table.players.any { it.name.key() == name.key() }) return
        val player = Player(name = name.trim(), avatar = image)
        edit(table.copy(players = table.players + player))
        if (image != null) photo(player, image)
    }

    fun photo(player: Player, data: String) {
        if (busy || shared != null || table.players.none { it.id == player.id }) return
        change(player.copy(avatar = data))
        if (player.name.isBlank()) return
        action("Photo kept locally. Save the game to retry.") {
            val updated = api.avatar(requireNotNull(login).token, player.name, data)
            persist(updated, table.copy(players = table.players.map {
                if (it.id == player.id) it.copy(avatar = null) else it
            }))
        }
    }

    private suspend fun persist(next: Login, draft: Table) {
        withContext(disk) { storage.save(origin, next, draft) }
        login = next
        table = draft
        offline = false
    }

    fun save() {
        if (busy || !table.ready || shared != null) return
        val current = login ?: return
        val pending = table.copy(playedAt = table.playedAt ?: Instant.now().toString())
        table = pending
        action("Could not save. Your table is still here.") {
            // Reuse the same game ID across retries, including process restarts.
            withContext(disk) { storage.saveTable(origin, current.club.id, pending) }
            val game = pending.record()
            for (player in pending.players) {
                val image = player.avatar ?: continue
                try {
                    api.avatar(current.token, player.name, image)
                } catch (_: Refused) {
                    message = "Some photos could not sync."
                }
            }
            val result = api.save(current.token, game)
            val next = pending.next()
            persist(result, next.copy(players = next.players.map { player ->
                if (player.avatar == result.club.avatars[player.name.key()]) player.copy(avatar = null) else player
            }))
            detail = game
            page = Page.Detail
            if (message == null) message = "Game saved"
        }
    }

    fun openGame(game: Game) {
        detail = game
        go(Page.Detail)
    }

    fun delete(game: Game) {
        if (shared != null) return
        action("Could not remove that game.") {
            persist(api.remove(requireNotNull(login).token, game.id), table)
            page = Page.Club
        }
    }

    fun share(game: Game?) = action("This snapshot is too large to share offline.") {
        shareUrl = api.share(if (shared == null) login else null, requireNotNull(club), game)
    }

    fun openLink(text: String, asImport: Boolean) = action("Invalid or unavailable share link.") {
        val snapshot = api.read(text)
        if (asImport) {
            importing = snapshot
        } else {
            if (shared == null) {
                previous = page
                previousDetail = detail
            }
            shared = snapshot
            detail = if (snapshot.single) snapshot.club.games.first() else null
            page = if (snapshot.single) Page.Detail else Page.Club
        }
    }
}
