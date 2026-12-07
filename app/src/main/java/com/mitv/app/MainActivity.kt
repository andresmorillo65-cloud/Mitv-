package com.mitv.app

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import kotlinx.coroutines.launch

data class Source(val name: String, val url: String, val keepGroups: Set<String>? = null)

val HISPANIC_COUNTRIES = setOf(
    "Argentina", "Bolivia", "Chile", "Colombia", "Costa Rica", "Cuba",
    "Dominican Republic", "Ecuador", "El Salvador", "Guatemala", "Honduras",
    "Mexico", "Nicaragua", "Panama", "Paraguay", "Peru", "Puerto Rico",
    "Spain", "Uruguay", "Venezuela",
)

val BUILT_IN_SOURCES = listOf(
    Source("iptv-org", "https://iptv-org.github.io/iptv/index.m3u"),
    Source("Pluto TV", "https://i.mjh.nz/PlutoTV/all.m3u8"),
    Source("Samsung TV Plus", "https://i.mjh.nz/SamsungTVPlus/all.m3u8"),
    Source("Países hispanos", "https://iptv-org.github.io/iptv/index.country.m3u", HISPANIC_COUNTRIES),
)
val DEFAULT_LIST = BUILT_IN_SOURCES[0].url

class VM : ViewModel() {
    var channels by mutableStateOf<List<Channel>>(emptyList())
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var favs by mutableStateOf<Set<String>>(emptySet())

    fun load(url: String, keepGroups: Set<String>? = null) = viewModelScope.launch {
        loading = true; error = null
        runCatching { M3u.load(url) }
            .onSuccess { list -> channels = if (keepGroups == null) list else list.filter { it.group in keepGroups } }
            .onFailure { error = "No se pudo cargar la lista" }
        loading = false
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme(colorScheme = darkColorScheme()) { App() } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(vm: VM = viewModel()) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("mitv", Context.MODE_PRIVATE) }
    var listUrl by remember { mutableStateOf(prefs.getString("url", DEFAULT_LIST)!!) }
    var sourceName by remember { mutableStateOf(prefs.getString("sourceName", BUILT_IN_SOURCES[0].name)!!) }
    var query by remember { mutableStateOf("") }
    var group by remember { mutableStateOf("Todos") }
    var playing by remember { mutableStateOf<Channel?>(null) }
    var settings by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        vm.favs = prefs.getStringSet("favs", emptySet())!!
        if (vm.channels.isEmpty()) {
            val keep = BUILT_IN_SOURCES.find { it.name == sourceName }?.keepGroups
            vm.load(listUrl, keep)
        }
    }

    playing?.let { Player(it) { playing = null }; return }

    val groups = remember(vm.channels) { listOf("Todos", "Favoritos") + vm.channels.map { it.group }.distinct().sorted() }
    val shown = vm.channels.filter {
        (group == "Todos" || (group == "Favoritos" && it.url in vm.favs) || it.group == group) &&
            it.name.contains(query, true)
    }

    Scaffold(topBar = {
        TopAppBar(title = { Text("MiTV") }, actions = {
            IconButton({ settings = true }) { Icon(Icons.Default.Settings, null) }
        })
    }) { pad ->
        Column(Modifier.padding(pad)) {
            LazyRow(contentPadding = PaddingValues(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(BUILT_IN_SOURCES) { src ->
                    FilterChip(src.name == sourceName, {
                        sourceName = src.name; listUrl = src.url
                        prefs.edit().putString("sourceName", src.name).putString("url", src.url).apply()
                        group = "Todos"; vm.load(src.url, src.keepGroups)
                    }, { Text(src.name) })
                }
                item { FilterChip(sourceName == "Personalizada", { settings = true }, { Text("Personalizada") }) }
            }
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(8.dp),
                placeholder = { Text("Buscar canal") }, singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, null) })
            LazyRow(contentPadding = PaddingValues(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(groups) { g -> FilterChip(g == group, { group = g }, { Text(g) }) }
            }
            if (vm.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            vm.error?.let { Text(it, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error) }
            LazyColumn(contentPadding = PaddingValues(8.dp)) {
                items(shown, key = { it.url + it.name }) { ch ->
                    Row(Modifier.fillMaxWidth().clickable { playing = ch }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        AsyncImage(ch.logo, null, Modifier.size(56.dp).clip(MaterialTheme.shapes.small),
                            contentScale = ContentScale.Fit)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(ch.name, maxLines = 1); Text(ch.group, style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton({
                            vm.favs = if (ch.url in vm.favs) vm.favs - ch.url else vm.favs + ch.url
                            prefs.edit().putStringSet("favs", vm.favs).apply()
                        }) {
                            Icon(if (ch.url in vm.favs) Icons.Default.Favorite else Icons.Default.FavoriteBorder, null)
                        }
                    }
                }
            }
        }
    }

    if (settings) {
        var tmp by remember { mutableStateOf(listUrl) }
        AlertDialog(onDismissRequest = { settings = false },
            title = { Text("URL de lista M3U") },
            text = { OutlinedTextField(tmp, { tmp = it }, singleLine = true) },
            confirmButton = { TextButton({
                listUrl = tmp; sourceName = "Personalizada"
                prefs.edit().putString("url", tmp).putString("sourceName", "Personalizada").apply()
                settings = false; vm.load(tmp)
            }) { Text("Cargar") } })
    }
}

@Composable
fun Player(ch: Channel, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val player = remember { ExoPlayer.Builder(ctx).build().apply {
        setMediaItem(MediaItem.fromUri(ch.url)); prepare(); playWhenReady = true } }
    DisposableEffect(Unit) { onDispose { player.release() } }
    BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize()) {
        AndroidView({ PlayerView(it).apply { this.player = player } }, Modifier.fillMaxSize())
        Surface(
            onClick = onClose,
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.55f),
            modifier = Modifier
                .padding(16.dp)
                .statusBarsPadding()
                .size(44.dp)
                .align(Alignment.TopStart)
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver", tint = Color.White)
            }
        }
    }
}
