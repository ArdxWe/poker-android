package app.ardxwe.table

import androidx.compose.ui.res.stringResource
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.*

@Composable
fun ClubCrest(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        // Match the web header's 20 × 28 cards and 7.2-unit overlap.
        val unit = size.minDimension / 40f
        translate(center.x - 20f * unit, center.y - 20f * unit) {
            scale(unit, unit, Offset.Zero) {
                fun card(x: Float, y: Float, angle: Float, paper: Color, ink: Color, suit: Path) {
                    translate(x, y) {
                        rotate(angle, Offset.Zero) {
                            val corner = CornerRadius(4f)
                            val shape = Size(20f, 28f)
                            for (step in 4 downTo 1) {
                                val blur = step * .55f
                                drawRoundRect(Color(0x100B192B), Offset(-10f - blur, -12.5f - blur),
                                    Size(20f + blur * 2, 28f + blur * 2), CornerRadius(4f + blur))
                            }
                            drawRoundRect(paper, Offset(-10f, -14f), shape, corner)
                            drawRoundRect(Color(0x80FFFEFA), Offset(-9.55f, -13.55f),
                                Size(19.1f, 27.1f), CornerRadius(3.55f), style = Stroke(.9f))
                            drawPath(suit, ink)
                        }
                    }
                }
                val heart = Path().apply {
                    moveTo(0f, 5.6f)
                    cubicTo(-1.1f, 3.6f, -5.5f, .5f, -5.5f, -2.3f)
                    cubicTo(-5.5f, -5.8f, -1.4f, -6.6f, 0f, -3.4f)
                    cubicTo(1.4f, -6.6f, 5.5f, -5.8f, 5.5f, -2.3f)
                    cubicTo(5.5f, .5f, 1.1f, 3.6f, 0f, 5.6f)
                }
                val spade = Path().apply {
                    moveTo(0f, -6.3f)
                    cubicTo(-1.4f, -4f, -5.5f, -1.7f, -5.5f, .8f)
                    cubicTo(-5.5f, 4f, -2.3f, 4.6f, -.4f, 2.4f)
                    quadraticTo(-.6f, 4.8f, -2.8f, 6.1f)
                    quadraticTo(0f, 5.5f, 2.8f, 6.1f)
                    quadraticTo(.6f, 4.8f, .4f, 2.4f)
                    cubicTo(2.3f, 4.6f, 5.5f, 4f, 5.5f, .8f)
                    cubicTo(5.5f, -1.7f, 1.4f, -4f, 0f, -6.3f)
                }
                card(13.6f, 20.7f, -14f, Color(0xFFE8D3BC), Color(0xFF90382D), heart)
                card(26.4f, 19.4f, 12f, Color(0xFFFCF3E3), Color(0xFF182B45), spade)
            }
        }
    }
}

@Composable
fun Access(model: ClubModel, onSettings: () -> Unit, onLink: () -> Unit, onImport: () -> Unit) {
    AccessContent(
        create = model.page == Page.Create, busy = model.busy, switching = model.login != null,
        source = model.importing, onBack = model::back, navigate = model::go,
        onJoin = model::join, onCreate = model::create, onRemove = { model.importing = null },
        onSettings = onSettings, onLink = onLink, onImport = onImport
    )
}

@Composable
private fun AccessContent(
    create: Boolean, busy: Boolean, switching: Boolean, source: Snapshot?,
    onBack: () -> Unit, navigate: (Page) -> Unit, onJoin: (String) -> Unit,
    onCreate: (String) -> Unit, onRemove: () -> Unit, onSettings: () -> Unit,
    onLink: () -> Unit, onImport: () -> Unit
) {
    var pass by remember { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var legacy by rememberSaveable { mutableStateOf(false) }
    var visible by remember { mutableStateOf(false) }
    val valid = if (create) name.isNotBlank() else if (legacy) pass.isNotBlank() else pass.length == 6
    fun submit() {
        if (!valid || busy) return
        if (create) onCreate(name) else onJoin(pass)
    }
    BoxWithConstraints(Modifier.widthIn(max = 540.dp).fillMaxSize()) {
        val minimum = maxHeight
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = minimum)) {
            val hero = (minimum * .34f).coerceIn(154.dp, 255.dp)
            Box(Modifier.fillMaxWidth().height(hero), contentAlignment = Alignment.Center) {

                if (switching) ActionIcon(onClick = onBack, modifier = Modifier.align(Alignment.TopStart)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color(0xFFFFF6E4))
                }
                ActionIcon(onClick = onSettings, modifier = Modifier.align(Alignment.TopEnd).padding(end = 6.dp)) {
                    Icon(Icons.Default.Settings, "Server settings", tint = Color(0xFFFFF6E4), modifier = Modifier.size(20.dp))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Wordmark(hero)
                }
            }
            Box {
                Column(Modifier.fillMaxWidth().padding(22.dp, 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BoxWithConstraints(Modifier.fillMaxWidth().clip(Panel)
                        .background(MaterialTheme.colorScheme.surfaceVariant).padding(4.dp)) {
                        val half = maxWidth / 2
                        val offset by animateDpAsState(if (create) half else 0.dp, tween(210), label = "Selected tab")
                        Box(Modifier.matchParentSize().padding(vertical = 3.dp)) {
                            Box(Modifier.offset(x = offset).width(half).fillMaxHeight()
                                .background(MaterialTheme.colorScheme.onSurface, Panel))
                        }
                        Row {
                            listOf("Join club", "Create club").forEachIndexed { index, label ->
                                val selected = create == (index == 1)
                                val ink by animateColorAsState(if (selected) Navy else MaterialTheme.colorScheme.onSurfaceVariant,
                                    tween(150), label = "Tab text")
                                Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(Panel)
                                    .selectable(selected, enabled = !busy, role = Role.Tab) {
                                        navigate(if (index == 0) Page.Join else Page.Create)
                                        visible = false
                                    }, contentAlignment = Alignment.Center) {
                                    Text(label, fontWeight = Bold, color = ink)
                                }
                            }
                        }
                    }
                    Column(Modifier.fillMaxWidth().animateContentSize(tween(200)).pageEntry(create, !create, 14),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (create) {
                            OutlinedTextField(name, { name = it.take(80) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                                label = { Text("Club name") }, shape = RoundedCornerShape(16.dp))
                            Text("You’ll get a six-digit password to share with your players.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (source == null) TextButton(onClick = onImport) { Text("Import game history") }
                            else TextButton(onClick = onRemove) {
                                Text("${source.club.games.size} games from ${source.club.name}  ·  Remove")
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(if (legacy) "Club password" else "Six-digit password", fontWeight = Bold, color = MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                TextButton(onClick = { visible = !visible }) { Text(if (visible) "Hide" else "Show") }
                            }
                            if (legacy) OutlinedTextField(pass, { pass = it }, singleLine = true,
                                modifier = Modifier.fillMaxWidth(), visualTransformation = if (visible) VisualTransformation.None
                                else PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                            else Pin(pass, { pass = it }, visible, ::submit)
                            TextButton(onClick = { pass = ""; legacy = !legacy; visible = false }) {
                                Text(if (legacy) "Use a six-digit password" else "Use an older password")
                            }
                        }
                    }
                    ActionButton(onClick = ::submit, enabled = valid && !busy, shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        colors = ButtonDefaults.buttonColors(disabledContainerColor = Color.White.copy(.14f),
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant)) {
                        Text(if (create) "Create club" else "Join club", fontWeight = Bold, fontSize = 17.sp)
                        Spacer(Modifier.width(10.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, null)
                    }
                    if (!create) TextButton(onClick = onLink, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                        Text("Open a shared link")
                    }
                }
            }
        }
    }
}

private val DisplayFace = FontFamily(
    Font(R.font.cormorant, FontWeight.SemiBold),
    Font(R.font.cormorant_italic, FontWeight.Medium, FontStyle.Italic)
)

@Composable
private fun Wordmark(height: Dp) {
    val name = stringResource(R.string.app_name)
    ClubCrest(Modifier.size(height * .32f))
    Spacer(Modifier.height(4.dp))
    Text(
        name,
        fontFamily = DisplayFace, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Medium, color = Color(0xFFFFF6E4),
        fontSize = 44.sp, lineHeight = 50.sp, letterSpacing = .3.sp, textAlign = TextAlign.Center
    )
    Spacer(Modifier.height(4.dp))
    Text(stringResource(R.string.app_tagline), color = Color(0xFFFFF9F0),
        fontFamily = DisplayFace, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Medium,
        fontSize = 18.sp, lineHeight = 22.sp, letterSpacing = .35.sp,
        textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 20.dp))
}

@androidx.compose.ui.tooling.preview.Preview(widthDp = 390, heightDp = 800)
@Composable
private fun JoinPreview() {
    var create by remember { mutableStateOf(false) }
    ClubTheme {
        Surface(modifier = Modifier.background(clubBackdrop), color = Color.Transparent) {
            AccessContent(create, false, false, null, {}, { create = it == Page.Create }, {}, {}, {}, {}, {}, {})
        }
    }
}

@Composable
private fun Pin(value: String, change: (String) -> Unit, visible: Boolean, submit: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    BasicTextField(value, { change(it.filter { c -> c in '0'..'9' }.take(6)) },
        modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { submit() }), cursorBrush = SolidColor(Color.Transparent),
        visualTransformation = PasswordVisualTransformation(),
        textStyle = MaterialTheme.typography.titleLarge.copy(color = Color.Transparent, letterSpacing = 28.sp),
        decorationBox = { inner ->
            Box {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    repeat(6) { i ->
                        val active = focused && i == value.length.coerceAtMost(5)
                        val outline = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        Box(Modifier.weight(1f).height(54.dp).border(if (active) 2.dp else 1.dp, outline, RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center) {
                            Text(if (i >= value.length) "" else if (visible) value[i].toString() else "•",
                                style = MaterialTheme.typography.headlineMedium, fontWeight = Bold, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
                Box(Modifier.matchParentSize(), contentAlignment = Alignment.CenterStart) { inner() }
            }
        })
}

@Composable
fun Password(model: ClubModel) {
    val password = model.login?.issued.orEmpty()
    val context = LocalContext.current
    Text("Your club is ready", style = MaterialTheme.typography.headlineMedium, fontWeight = Bold)
    Text("Save this password. Anyone with it can join and edit the club.")
    Surface(color = MaterialTheme.colorScheme.surface, shape = Panel, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("CLUB PASSWORD", color = Sand, letterSpacing = 2.sp)
            Text(password, color = Color.White, fontSize = 34.sp, letterSpacing = 5.sp, fontWeight = Bold)
            Row {
                TextButton(onClick = {
                    val clipboard = context.getSystemService(android.content.ClipboardManager::class.java)
                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Club password", password))
                    model.message = "Password copied"
                }) { Text("Copy", color = Sand) }
                TextButton(onClick = { context.shareText(password) }) { Text("Share", color = Sand) }
            }
        }
    }
    ActionButton(onClick = model::enter, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)) { Text("Enter club") }
}
