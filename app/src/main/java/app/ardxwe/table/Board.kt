package app.ardxwe.table

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun Face(name: String, photo: String?, modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.surfaceVariant) {
    val image by produceState<Bitmap?>(null, photo) {
        value = null
        if (photo != null && validPhoto(photo)) value = withContext(Dispatchers.Default) {
            runCatching {
                val bytes = Base64.decode(photo.substringAfter(','), Base64.DEFAULT)
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                if (options.outWidth in 1..512 && options.outHeight in 1..512)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size) else null
            }.getOrNull()
        }
    }
    Box(modifier.size(40.dp).clip(CircleShape).background(tint),
        contentAlignment = Alignment.Center) {
        val avatar = image
        if (avatar != null) Image(avatar.asImageBitmap(), null, Modifier.fillMaxSize())
        else Text(name.trim().split(' ', '-', '_').filter { it.isNotEmpty() }.take(2)
            .joinToString("") { it.take(1) }.uppercase().ifEmpty { "+" },
            color = MaterialTheme.colorScheme.primary, fontWeight = Bold)
    }
}

@Composable
fun Net(amount: Long?, modifier: Modifier = Modifier) {

    val ink = when {
        amount == null || amount == 0L -> MaterialTheme.colorScheme.onSurfaceVariant
        amount > 0 -> Color(0xFFFFC8BE)
        else -> Color(0xFFB5F5D6)
    }
    Text(amount?.signed() ?: "—", modifier, color = ink, fontWeight = Bold, textAlign = TextAlign.End)
}

// Budget for nine seats and the dividers. Larger text can still expand each row.
private fun nineSeatHeight(space: Dp) = ((space - 12.dp) / 9).coerceIn(34.dp, 56.dp)

@Composable
fun Home(model: ClubModel, club: Club, viewport: Dp) {
    val ranks = remember(club.games) { club.ranks() }
    var remove by remember { mutableStateOf<Game?>(null) }
    if (club.games.isEmpty()) {
        Column(Modifier.fillMaxWidth().padding(vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("No games yet", style = MaterialTheme.typography.titleLarge, fontWeight = Bold)
            Text("Save your first game to see the ranking.", color = Sand)
        }
        return
    }
    Text("Ranking", color = Sand, style = MaterialTheme.typography.titleMedium, fontWeight = Bold)
    Surface(shape = Panel) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp)) {
            // Leave room for both headings, spacing and card padding.
            val rowHeight = nineSeatHeight(viewport - 104.dp)
            ranks.forEachIndexed { i, row ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(.32f))
                Row(Modifier.fillMaxWidth().heightIn(min = rowHeight), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text((i + 1).toString(), Modifier.widthIn(min = 20.dp), fontWeight = Bold,
                        color = if (i == 0) Gold else MaterialTheme.colorScheme.onSurfaceVariant)
                    Face(row.name, club.avatars[row.name.key()], Modifier.size((rowHeight - 8.dp).coerceAtMost(36.dp)))
                    Text(row.name, Modifier.weight(1f), fontWeight = Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (row.games == 1) "1 game" else "${row.games} games",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Net(row.net, Modifier.widthIn(min = 56.dp))
                }
            }

        }
    }
    Text("History", color = Sand, style = MaterialTheme.typography.titleMedium, fontWeight = Bold)
    Surface(shape = Panel) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp)) {
            club.games.forEachIndexed { index, game ->
                if (index != 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(.32f))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).clickable { model.openGame(game) }.padding(vertical = 14.dp)) {
                        Text(game.title.ifEmpty { game.date() }, fontWeight = Bold)
                        Text(if (game.title.isBlank()) "${game.players.size} players" else game.date(),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    ActionIcon(onClick = { model.share(game) }) { Icon(Icons.Default.Share, "Share game") }
                    if (model.shared == null) ActionIcon(onClick = { remove = game }) {
                        Icon(Icons.Default.Delete, "Remove game", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
    remove?.let { game ->
        AlertDialog(onDismissRequest = { remove = null },
            title = { Text("Remove this game?") },
            text = { Text(game.title.ifBlank { game.date() } + " will be removed for everyone in this club.") },
            confirmButton = { TextButton(onClick = { remove = null; model.delete(game) }) {
                Text("Remove", color = MaterialTheme.colorScheme.error)
            } },
            dismissButton = { TextButton(onClick = { remove = null }) { Text("Cancel") } })
    }
}

@Composable
fun Details(game: Game, avatars: Map<String, String>, viewport: Dp) {
    val results = remember(game) {
        game.players.sortedWith(compareByDescending<ResultRow> { it.net }.thenBy { it.name.key() })
    }
    val rowHeight = nineSeatHeight(viewport - 104.dp)
    Surface(shape = Panel, modifier = Modifier.fillMaxWidth()) {
        Column {
            Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(game.date(), color = Sand, style = MaterialTheme.typography.bodySmall)
                Text("${results.size} players  ·  ${game.oneBuyIn.amount()} per buy-in",
                    color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = Bold)
            }
            Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                ResultLine(null, null, 32.dp)
                results.forEach { row ->
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(.32f))
                    ResultLine(row, avatars[row.name.key()], rowHeight)
                }
            }
        }
    }
}

@Composable
private fun ResultLine(result: ResultRow?, avatar: String?, height: Dp) {
    Row(Modifier.fillMaxWidth().heightIn(min = height).padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        if (result == null) {
            ProvideTextStyle(MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)) {
                Text("Player", Modifier.weight(2f))
                Text("Buy-ins", Modifier.weight(1f), textAlign = TextAlign.End)
                Text("Left", Modifier.weight(1f), textAlign = TextAlign.End)
                Text("Net", Modifier.weight(1.15f), textAlign = TextAlign.End)
            }
        } else {
            Row(Modifier.weight(2f), verticalAlignment = Alignment.CenterVertically) {
                Face(result.name, avatar, Modifier.size((height - 8.dp).coerceAtMost(34.dp)))
                Spacer(Modifier.width(6.dp))
                Text(result.name, fontWeight = Bold, style = MaterialTheme.typography.titleSmall)
            }
            Text(result.buyIns.amount(), Modifier.weight(1f), textAlign = TextAlign.End,
                style = MaterialTheme.typography.bodyMedium)
            Text(result.left.amount(), Modifier.weight(1f), textAlign = TextAlign.End,
                style = MaterialTheme.typography.bodyMedium)
            Net(result.net, Modifier.weight(1.15f))
        }
    }
}
