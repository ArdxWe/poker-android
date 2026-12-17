package app.ardxwe.table

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.BasicTextField

import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.*

private fun crop(resolver: ContentResolver, uri: Uri): String {
    require(uri.scheme == "content")
    val bitmap = if (Build.VERSION.SDK_INT >= 28) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetSampleSize((maxOf(info.size.width, info.size.height) / 640).coerceAtLeast(1))
        }
    } else {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        opts.inJustDecodeBounds = false
        while (maxOf(opts.outWidth, opts.outHeight) / opts.inSampleSize > 1024) opts.inSampleSize *= 2
        requireNotNull(resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) })
    }
    val side = minOf(bitmap.height, bitmap.width)
    val square = Bitmap.createBitmap(bitmap, (bitmap.width - side) / 2, (bitmap.height - side) / 2, side, side)
    val output = ByteArrayOutputStream()
    check(Bitmap.createScaledBitmap(square, 96, 96, true).compress(Bitmap.CompressFormat.JPEG, 76, output))
    return "data:image/jpeg;base64," + Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
}

@Composable
private fun NumberField(label: String, value: Long?, modifier: Modifier, enabled: Boolean, change: (Long?) -> Unit) {
    OutlinedTextField(value?.toString().orEmpty(), { raw ->
        if (raw.length <= 8 && raw.all { it in '0'..'9' }) change(raw.toLongOrNull())
    }, enabled = enabled, label = { Text(label, fontSize = 12.sp) }, singleLine = true,
        shape = RoundedCornerShape(14.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier)
}

@Composable
private fun ChipInput(label: String, value: Long?, modifier: Modifier, enabled: Boolean, outlined: Boolean = false, change: (Long?) -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    BasicTextField(value?.toString().orEmpty(), { raw ->
        if (raw.length <= 8 && raw.all { it in '0'..'9' }) change(raw.toLongOrNull())
    }, enabled = enabled, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        textStyle = MaterialTheme.typography.titleSmall.copy(color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        modifier = modifier.semantics { contentDescription = label }.onFocusChanged { focused = it.isFocused }
            .border(1.dp, if (focused) colors.primary else if (outlined) colors.outlineVariant.copy(.75f) else Color.Transparent, RoundedCornerShape(10.dp)),
        decorationBox = { input ->
            Box(Modifier.fillMaxWidth().heightIn(min = 32.dp), contentAlignment = Alignment.Center) {
                if (value == null && !focused) Text("—", color = MaterialTheme.colorScheme.onSurfaceVariant)
                input()
            }
        })
}

@Composable
fun Editor(model: ClubModel) {
    val table = model.table
    val club = model.login?.club ?: return
    var name by rememberSaveable { mutableStateOf("") }
    var avatar by remember { mutableStateOf<String?>(null) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var photoTarget by rememberSaveable { mutableStateOf<String?>(null) }
    var processing by remember { mutableStateOf(false) }
    var dialog by rememberSaveable { mutableStateOf("") }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            processing = true
            try {
                val image = withContext(Dispatchers.IO) { crop(context.contentResolver, uri) }
                if (photoTarget == null) avatar = image
                else model.table.players.find { it.id == photoTarget }?.let { model.photo(it, image) }
            } catch (_: Exception) {
                model.message = "Could not open this photo."
            } finally { processing = false }
        }
    }
    val enabled = !model.busy && !processing
    val tones = remember {
        listOf(Color(0xFFDCE7F4), Color(0xFFF2DDCF), Color(0xFFD6E9E2), Color(0xFFE7DFF1), Color(0xFFF3E6C8))
    }
    @Composable
    fun PhotoButton(player: Player?, index: Int = 0) {
        ActionIcon(enabled = enabled, onClick = {
            photoTarget = player?.id
            picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
        }, modifier = Modifier.size(36.dp).semantics { contentDescription = "Choose player photo" }) {
            if (player == null && avatar == null) Icon(Icons.Default.AccountCircle, null, Modifier.size(38.dp))
            else ProvideTextStyle(MaterialTheme.typography.labelMedium) {
                Face(player?.name ?: name, if (player == null) avatar else player.avatar ?: club.avatars[player.name.key()],
                    Modifier.size(28.dp), tones[index % tones.size].copy(alpha = .16f))
            }
        }
    }

    val seated = table.players.map { it.name.key() }.toSet()
    val available = remember(club.games) { club.playerSuggestions() }.filter { it.key() !in seated }
    var expanded by rememberSaveable(club.id) { mutableStateOf(false) }
    var searching by rememberSaveable(club.id) { mutableStateOf(false) }
    var query by rememberSaveable(club.id) { mutableStateOf("") }
    val visible = visiblePlayers(available, query, expanded)
    var unit by rememberSaveable { mutableStateOf<Long?>(null) }
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier
            .padding(horizontal = 6.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (table.players.isEmpty()) {
                ClubCrest(Modifier.padding(horizontal = 8.dp).size(42.dp))
                Text(club.name, Modifier.weight(1f), color = Color.White, fontWeight = Bold,
                    style = MaterialTheme.typography.titleMedium)
            }
            Surface(shape = RoundedCornerShape(12.dp), color = Color.White.copy(.09f), contentColor = Sand,
                enabled = enabled, onClick = { unit = table.oneBuyIn; dialog = "unit" }) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Per buy-in", style = MaterialTheme.typography.labelSmall)
                        Icon(Icons.Default.Edit, "Edit buy-in", Modifier.padding(start = 4.dp).size(12.dp))
                    }
                    TableTotal(table.oneBuyIn)
                }
            }
            if (table.players.isNotEmpty()) {
                listOf("Buy-ins" to table.units, "Total in" to table.total, "Total left" to table.left).forEach { (label, value) ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(label, color = Sand, style = MaterialTheme.typography.labelSmall)
                        TableTotal(value)
                    }
                }
            }
        }
    }
    if (dialog == "unit" || dialog == "add") {
        val adding = dialog == "add"
        val valid = if (adding) name.isNotBlank() && name.key() !in seated else (unit ?: 0) > 0
        AlertDialog(onDismissRequest = { dialog = "" }, containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(if (adding) "New player" else "Chips per buy-in") },
            text = {
                if (adding) Row(verticalAlignment = Alignment.CenterVertically) {
                    PhotoButton(null)
                    Spacer(Modifier.width(8.dp))
                    OutlinedTextField(name, { name = it.take(80) }, enabled = enabled, singleLine = true,
                        isError = name.isNotBlank() && name.key() in seated,
                        label = { Text("Player name") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp))
                } else NumberField("Chips", unit, Modifier.fillMaxWidth(), enabled) { unit = it }
            },
            confirmButton = { ActionButton(enabled = enabled && valid, onClick = {
                if (adding) {
                    model.add(name, avatar)
                    name = ""
                    avatar = null
                } else model.edit(table.copy(oneBuyIn = requireNotNull(unit)))
                dialog = ""
            }) { Text(if (adding) "Add player" else "Apply") } },
            dismissButton = { TextButton(onClick = { dialog = "" }) { Text("Cancel") } })
    }
    if (table.players.isNotEmpty()) Surface(shape = Panel, modifier = Modifier.fillMaxWidth().animateContentSize()) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
            ProvideTextStyle(MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)) {
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Spacer(Modifier.width(8.dp))
                    Text("Players · ${table.players.size}", Modifier.weight(1f))
                    Text("Buy-ins", Modifier.width(106.dp), textAlign = TextAlign.Center)
                    Spacer(Modifier.width(10.dp))
                    Text("Chips left", Modifier.width(72.dp), textAlign = TextAlign.Center)
                }
            }
            table.players.forEachIndexed { index, player ->
                key(player.id) {
                    if (index > 0) HorizontalDivider(Modifier.padding(start = 42.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(.48f))
                    Row(Modifier.fillMaxWidth().heightIn(min = 42.dp), verticalAlignment = Alignment.CenterVertically) {
                        PhotoButton(player, index)
                        if (editing == player.id) {
                            OutlinedTextField(player.name, { new ->
                                model.change(player.copy(name = new.take(80),
                                    avatar = player.avatar.takeIf { new.key() == player.name.key() }))
                            }, modifier = Modifier.weight(1f), enabled = enabled, singleLine = true, label = { Text("Name") })
                            ActionIcon(enabled = enabled, onClick = {
                                model.edit(table.copy(players = table.players - player))
                                editing = null
                            }) { Icon(Icons.Default.Delete, "Remove player") }
                            ActionIcon(enabled = enabled, onClick = { editing = null }) { Icon(Icons.Default.Check, "Done") }
                        } else {
                            Column(Modifier.weight(1f).padding(horizontal = 5.dp).clickable(enabled = enabled, onClickLabel = "Edit player") {
                                editing = player.id
                            }.heightIn(min = 36.dp), verticalArrangement = Arrangement.Center) {
                                Text(player.name.ifBlank { "Player" }, style = MaterialTheme.typography.labelLarge, fontWeight = Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (player.left != null) ProvideTextStyle(MaterialTheme.typography.labelSmall) { Net(player.net(table.oneBuyIn)) }
                            }
                            Row(Modifier.width(106.dp).background(MaterialTheme.colorScheme.background, Panel),
                                verticalAlignment = Alignment.CenterVertically) {
                                ActionIcon(enabled = enabled && player.buyIns > 0, onClick = {
                                    model.change(player.copy(buyIns = player.buyIns - 1))
                                }, modifier = Modifier.size(32.dp).semantics { contentDescription = "Remove a buy-in" }) {
                                    Text("−", fontSize = 18.sp)
                                }
                                ChipInput("Buy-ins", player.buyIns, Modifier.weight(1f), enabled) {
                                    model.change(player.copy(buyIns = it ?: 0))
                                }
                                ActionIcon(enabled = enabled && player.buyIns < 99999999, modifier = Modifier.size(32.dp), onClick = {
                                    model.change(player.copy(buyIns = player.buyIns + 1))
                                }) { Icon(Icons.Default.Add, "Add a buy-in", Modifier.size(17.dp)) }
                            }
                            Spacer(Modifier.width(10.dp))
                            ChipInput("Chips left", player.left, Modifier.width(72.dp), enabled, outlined = true) {
                                model.change(player.copy(left = it))
                            }
                        }
                    }
                }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(onClick = { dialog = "add" }, enabled = enabled,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
            Icon(Icons.Default.Add, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("New player")
        }
        if (available.isNotEmpty()) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(if (table.players.isEmpty()) "Choose players" else "Add players",
                Modifier.weight(1f), fontWeight = Bold, style = MaterialTheme.typography.titleMedium)
            ActionIcon(onClick = { searching = !searching; query = "" }) {
                if (searching) Icon(Icons.Default.Close, "Close search")
                else Icon(Icons.Default.Search, "Search players")
            }
        }
        if (searching && available.isNotEmpty()) {
            OutlinedTextField(query, { query = it.take(80) }, singleLine = true,
                placeholder = { Text("Search players") }, shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth())
            if (visible.isEmpty()) Text("No matching players", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        visible.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { candidate ->
                    Surface(onClick = { model.add(candidate, null); query = "" }, enabled = enabled,
                        modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp)) {
                        Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Face(candidate, club.avatars[candidate.key()], Modifier.size(34.dp))
                            Text(candidate, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Icon(Icons.Default.Add, "Add ${candidate}", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        if (available.size > QUICK_PICK_COUNT && query.isBlank()) {
            TextButton(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) {
                Text(if (expanded) "Show less" else "View all (${available.size})")
            }
        }
    }
    val missing = table.players.count { it.left == null }
    val warning = when {
        table.oneBuyIn == 0L -> "Enter a positive buy-in."
        table.players.any { it.name.isBlank() } -> "Enter a name for each player."
        missing > 0 -> "Enter remaining chips, or 0 for an empty stack."
        table.balance != 0L -> "Chips left minus total in: ${table.balance.signed()}"
        else -> null
    }
    if (warning != null) Text(warning, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (table.players.isNotEmpty()) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(enabled = enabled, onClick = { dialog = "clear" }) { Text("Clear") }
            ActionButton(enabled = enabled && table.ready, onClick = { dialog = "save" }, modifier = Modifier.weight(1f)) {
                Text("Save game")
            }
        }
    }
    if (dialog == "clear" || dialog == "save") {
        val clear = dialog == "clear"
        AlertDialog(onDismissRequest = { dialog = "" },
            title = { Text(if (clear) "Clear all players?" else "Save game") },
            text = {
                if (clear) Text("This clears only the current table.")
                else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (warning != null) Text(warning, color = MaterialTheme.colorScheme.error)
                    OutlinedTextField(table.title, { model.edit(table.copy(title = it.take(120))) },
                        singleLine = true, label = { Text("Game name (optional)") })
                }
            },
            confirmButton = { ActionButton(onClick = {
                if (clear) model.edit(Table(oneBuyIn = table.oneBuyIn)) else model.save()
                dialog = ""
            }) { Text(if (clear) "Clear" else if (table.balance == 0L) "Save" else "Save anyway") } },
            dismissButton = { TextButton(onClick = { dialog = "" }) { Text("Cancel") } })
    }
}
