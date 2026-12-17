package app.ardxwe.table

import androidx.compose.ui.res.stringResource

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.ui.platform.LocalWindowInfo
import java.security.MessageDigest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.ui.platform.LocalView

class MainActivity : ComponentActivity() {
    private val model by viewModels<ClubModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) receive(intent)
        setContent { ClubTheme { PokerApp(model) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receive(intent)
    }

    private fun receive(input: Intent) {
        if (input.action == Intent.ACTION_SEND) {
            model.incoming = input.getStringExtra(Intent.EXTRA_TEXT)?.take(65000)
        }
    }
}

private fun Context.newClipboardShare(origin: String): String? {
    val clip = try {
        getSystemService(ClipboardManager::class.java)?.primaryClip
    } catch (_: SecurityException) {
        null
    } ?: return null
    if (clip.itemCount != 1 || clip.description.extras?.getBoolean("android.content.extra.IS_SENSITIVE") == true) return null
    val text = clip.getItemAt(0).text ?: return null
    if (text.length > 65000) return null
    val link = clipboardShare(text.toString(), origin) ?: return null
    // Remember the copy event across restarts without keeping the link or clipboard contents.
    val digest = MessageDigest.getInstance("SHA-256").digest(link.toByteArray())
    val stamp = clip.description.timestamp.toString() + ":" + android.util.Base64.encodeToString(digest, android.util.Base64.NO_WRAP)
    val prefs = getSharedPreferences("share_events", Context.MODE_PRIVATE)
    if (prefs.getString("last", null) == stamp) return null
    prefs.edit().putString("last", stamp).apply()
    return link
}

val Navy = Color(0xFF182B45)
val Sand = Color(0xFFFFEAD4)
val Gold = Color(0xFFFFD992)
private val Ivory = Color(0xFFFFF6E4)
private val Mist = Color(0xFF435D75)
val clubBackdrop = Brush.verticalGradient(listOf(Color(0xFF668199), Color(0xFF536E86), Mist))
private val clubColors = darkColorScheme(
    primary = Sand, onPrimary = Navy,
    background = Mist, onBackground = Ivory,
    surface = Color(0xFF476178), onSurface = Ivory, surfaceTint = Color.Transparent,
    surfaceVariant = Color.White.copy(.09f), onSurfaceVariant = Color(0xFFF0F5FA),
    surfaceContainer = Color(0xFF4A647C), surfaceContainerHigh = Color(0xFF4A647C),
    surfaceContainerHighest = Color(0xFF536D84),
    inverseSurface = Ivory, inverseOnSurface = Navy, inversePrimary = Mist,
    outline = Color(0xFFC7D5E1), outlineVariant = Color(0xFFB3C6D7),
    error = Color(0xFFFFC8BE)
)

@Composable
fun ClubTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = clubColors, content = content)
}

val Bold = FontWeight.Bold
val Panel = RoundedCornerShape(22.dp)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PokerApp(model: ClubModel) {
    val context = LocalContext.current
    val snack = remember { SnackbarHostState() }
    var dialog by rememberSaveable { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    val page = model.page
    val access = page == Page.Join || page == Page.Create
    val route = if (access) Page.Join else page
    var previousRoute by remember { mutableStateOf(Page.Loading) }
    val backwards = remember(route) {
        route == Page.Club && (previousRoute == Page.Table || previousRoute == Page.Detail) ||
            route == Page.Join && previousRoute == Page.Club
    }
    SideEffect { previousRoute = route }
    val ink = MaterialTheme.colorScheme.onBackground
    val accent = MaterialTheme.colorScheme.primary
    val view = LocalView.current
    SideEffect {
        val window = (context as? ComponentActivity)?.window
        if (window != null) {
            androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = false
            }
        }
    }
    val shared = model.shared != null
    val canBack = shared || page == Page.Detail || page == Page.Table ||
        page == Page.Create || (page == Page.Join && model.login != null)
    val scroll = rememberScrollState()
    val homeScroll = rememberScrollState()
    val board = model.club
    var checkClipboard by remember { mutableStateOf(false) }
    val focused = LocalWindowInfo.current.isWindowFocused
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        checkClipboard = dialog.isEmpty() && model.incoming == null
        model.refresh()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { checkClipboard = false }
    LaunchedEffect(checkClipboard, focused, page, model.busy) {
        if (!checkClipboard || page == Page.Loading) return@LaunchedEffect
        if (dialog.isNotEmpty() || model.incoming != null || page == Page.Password) {
            checkClipboard = false
            return@LaunchedEffect
        }
        if (!focused || model.busy) return@LaunchedEffect
        checkClipboard = false
        context.newClipboardShare(model.origin)?.let { model.openLink(it, asImport = false) }
    }
    BackHandler(enabled = canBack || model.busy || page == Page.Password) { model.back() }
    LaunchedEffect(page) {
        if (page != Page.Club) scroll.scrollTo(0)
        if (page == Page.Join) homeScroll.scrollTo(0)
    }
    LaunchedEffect(model.message) {
        model.message?.let {
            snack.currentSnackbarData?.dismiss()
            snack.showSnackbar(it)
            if (model.message == it) model.message = null
        }
    }
    LaunchedEffect(model.shareUrl) {
        model.shareUrl?.let {
            model.shareUrl = null
            context.shareText(it)
        }
    }
    LaunchedEffect(model.incoming, page, model.busy) {
        if (model.incoming != null && page != Page.Loading && !model.busy) dialog = "link"
    }

    Scaffold(
        modifier = Modifier.background(clubBackdrop),
        containerColor = Color.Transparent,
        contentColor = ink,
        snackbarHost = { SnackbarHost(snack) },
        topBar = {
            if (!access && page != Page.Loading) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent, titleContentColor = ink,
                        navigationIconContentColor = ink,
                        actionIconContentColor = accent
                    ),
                    title = {
                        val heading = when (page) {
                            Page.Club -> board?.name ?: stringResource(R.string.app_name)
                            Page.Table -> "New game"
                            Page.Detail -> model.detail?.title?.ifBlank { "Game results" } ?: "Game results"
                            else -> stringResource(R.string.app_name)
                        }
                        val switchable = page == Page.Club && !shared
                        val titleModifier = if (switchable) Modifier.heightIn(min = 48.dp)
                            .clickable(enabled = !model.busy, onClickLabel = "Switch club") { model.go(Page.Join) }
                        else Modifier
                        Row(titleModifier.pageEntry(route, backwards, 12), verticalAlignment = Alignment.CenterVertically) {
                            if (page == Page.Club) {
                                ClubCrest(Modifier.size(38.dp))
                                Spacer(Modifier.width(10.dp))
                            }
                            Text(heading, Modifier.weight(1f, fill = false), maxLines = 1,
                                overflow = TextOverflow.Ellipsis, fontWeight = Bold)
                            if (switchable) {
                                Icon(Icons.Default.KeyboardArrowDown, null, Modifier.padding(start = 4.dp), tint = accent)
                            }
                        }
                    },
                    navigationIcon = {
                        if (canBack) ActionIcon(onClick = model::back) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                        }
                    },
                    actions = {
                        if (page == Page.Detail || (page == Page.Club && !board?.games.isNullOrEmpty())) {
                            ActionIcon(enabled = !model.busy, onClick = {
                                model.share(if (page == Page.Detail) model.detail else null)
                            }) { Icon(Icons.Default.Share, "Share") }
                        }
                        if (page == Page.Club && !shared) {
                            Box {
                                ActionIcon(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Club options") }
                                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                    DropdownMenuItem(text = { Text("Switch club") }, enabled = !model.busy, onClick = {
                                        menu = false
                                        model.go(Page.Join)
                                    })
                                    DropdownMenuItem(text = { Text("Open shared link") }, onClick = {
                                        menu = false
                                        dialog = "link"
                                    })

                                }
                            }
                        }
                    }
                )
            }
        },
        bottomBar = {
            if (page == Page.Club && !shared) {
                Surface(color = Color.Transparent) {
                    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp, 10.dp), contentAlignment = Alignment.Center) {
                        ActionButton(onClick = { model.go(Page.Table) }, enabled = !model.busy,
                            colors = ButtonDefaults.buttonColors(containerColor = Sand, contentColor = Navy),
                            modifier = Modifier.pageEntry(route, backwards, 12).widthIn(max = 540.dp).fillMaxWidth().heightIn(min = 54.dp)) {
                            Icon(Icons.Default.Add, null)
                            Spacer(Modifier.width(8.dp))
                            Text(if (model.table.players.any { it.left != null }) "Resume game" else "New game", fontWeight = Bold)
                        }
                    }
                }
            }
        }
    ) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding).imePadding().pageEntry(route, backwards), contentAlignment = Alignment.TopCenter) {
            if (page == Page.Loading) CircularProgressIndicator(Modifier.align(Alignment.Center))
            else if (access) {
                Access(model, onSettings = { dialog = "server" }, onLink = { dialog = "link" },
                    onImport = { dialog = "import" })
            } else {
                Column(
                    Modifier.widthIn(max = 600.dp).fillMaxSize()
                        .verticalScroll(if (page == Page.Club) homeScroll else scroll)
                        .padding(horizontal = 16.dp).padding(bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (model.offline && !shared) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Offline · Showing saved data", Modifier.weight(1f))
                            TextButton(onClick = { model.refresh() }) { Text("Retry", color = accent) }
                        }
                    }
                    if (shared) Text("Read only  ·  ${board?.name}", color = accent)
                    when (page) {
                        Page.Password -> Password(model)
                        Page.Club -> board?.let { Home(model, it, this@BoxWithConstraints.maxHeight) }
                        Page.Detail -> model.detail?.let { Details(it, board?.avatars.orEmpty(), this@BoxWithConstraints.maxHeight) }
                        Page.Table -> Editor(model)
                        else -> Unit
                    }
                }
            }
            if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
    if (dialog.isNotEmpty()) {
        val settings = dialog == "server"
        val importing = dialog == "import"
        var input by rememberSaveable(dialog) { mutableStateOf(if (settings) model.origin else model.incoming.orEmpty()) }
        fun dismiss() { model.incoming = null; dialog = "" }
        AlertDialog(
            onDismissRequest = ::dismiss,
            title = { Text(if (settings) "Club server" else if (importing) "Import history" else "Open shared link") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (settings && model.login != null) Text("Changing the server signs you out. Drafts stay on this device.")
                    OutlinedTextField(input, { input = it }, label = { Text(if (settings) "Server URL" else "Game or club link") },
                        maxLines = 4, modifier = Modifier.fillMaxWidth())
                    if (settings) TextButton(onClick = { input = LIVE }) { Text("Use default") }
                }
            },
            confirmButton = {
                ActionButton(enabled = !model.busy && input.isNotBlank(), onClick = {
                    if (settings) model.setServer(input) else model.openLink(input, importing)
                    dismiss()
                }) { Text(if (settings) "Save" else if (importing) "Preview" else "Open") }
            },
            dismissButton = { TextButton(onClick = ::dismiss) { Text("Cancel") } }
        )
    }
}

fun android.content.Context.shareText(text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    startActivity(Intent.createChooser(intent, null))
}
