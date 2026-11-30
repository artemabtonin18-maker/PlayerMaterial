package com.example.myplayer
package com.example.myplayer

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import kotlin.math.max

@Composable
fun PlayerScreen(vm: PlayerViewModel = viewModel()) {
    val settings = PlayerHolder.settings
    MyPlayerTheme(themeMode = settings.themeMode, dynamic = settings.dynamicColor) {
        MainContent(vm)
    }
}

@Composable
private fun MainContent(vm: PlayerViewModel) {
    val context = LocalContext.current
    val audioPermission = if (Build.VERSION.SDK_INT >= 33) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
        )
    }

    val audioLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { result ->
        granted = result
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        if (!granted) audioLauncher.launch(audioPermission)
    }

    LaunchedEffect(granted) {
        if (granted) {
            vm.loadTracks()
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    var tab by rememberSaveable { mutableStateOf(0) }
    var showFull by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        bottomBar = {
            Column {
                MiniPlayer(vm = vm, onOpen = { showFull = true })
                NavigationBar {
                    NavigationBarItem(
                        selected = tab == 0,
                        onClick = { tab = 0 },
                        icon = { Text("♫") },
                        label = { Text(stringResource(R.string.nav_tracks)) }
                    )
                    NavigationBarItem(
                        selected = tab == 1,
                        onClick = { tab = 1 },
                        icon = { Text("♥") },
                        label = { Text(stringResource(R.string.nav_favorites)) }
                    )
                    NavigationBarItem(
                        selected = tab == 2,
                        onClick = { tab = 2 },
                        icon = { Text("EQ") },
                        label = { Text(stringResource(R.string.nav_equalizer)) }
                    )
                    NavigationBarItem(
                        selected = tab == 3,
                        onClick = { tab = 3 },
                        icon = { Text("⚙") },
                        label = { Text(stringResource(R.string.nav_settings)) }
                    )
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .glassBackdrop()
        ) {
            Crossfade(targetState = tab, label = "tabs") { t ->
                when (t) {
                    0 -> LibraryTab(vm, granted)
                    1 -> FavoritesTab(vm)
                    2 -> EqualizerTab()
                    else -> SettingsTab(vm)
                }
            }
        }
    }

    if (showFull) {
        FullPlayerSheet(vm = vm, onDismiss = { showFull = false })
    }
}

private fun playTrack(vm: PlayerViewModel, index: Int, track: Track) {
    vm.playAt(index)
    DevLog.add("Играет: ${track.title}")
}

private fun startTimer(minutes: Int) {
    PlayerHolder.startSleepTimer(minutes)
    DevLog.add("Таймер сна: $minutes мин")
}

// Сортировка: 0 — по названию, 1 — по исполнителю, 2 — по длительности
private fun sortIndexed(list: List<IndexedValue<Track>>, mode: Int): List<IndexedValue<Track>> =
    when (mode) {
        1 -> list.sortedBy { it.value.artist.lowercase() }
        2 -> list.sortedBy { it.value.durationMs }
        else -> list.sortedBy { it.value.title.lowercase() }
    }

@Composable
private fun LibraryTab(vm: PlayerViewModel, granted: Boolean) {
    val tracks by vm.tracks.collectAsState()
    var mode by rememberSaveable { mutableStateOf(0) }
    var pickTrackId by rememberSaveable { mutableStateOf(-1L) }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text(stringResource(R.string.library_title), style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                0 to R.string.mode_tracks,
                1 to R.string.mode_playlists,
                2 to R.string.mode_stats
            ).forEach { (m, label) ->
                FilterChip(
                    selected = mode == m,
                    onClick = { mode = m },
                    label = { Text(stringResource(label)) }
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        when (mode) {
            0 -> TracksSection(
                vm = vm,
                tracks = tracks,
                granted = granted,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                onLongPress = { pickTrackId = it }
            )
            1 -> PlaylistsSection(
                vm = vm,
                tracks = tracks,
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
            else -> StatsSection(
                vm = vm,
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
        }
    }

    if (pickTrackId >= 0L) {
        AddToPlaylistDialog(vm = vm, trackId = pickTrackId, onDismiss = { pickTrackId = -1L })
    }
}

@Composable
private fun TracksSection(
    vm: PlayerViewModel,
    tracks: List<Track>,
    granted: Boolean,
    modifier: Modifier,
    onLongPress: (Long) -> Unit
) {
    val currentIndex by vm.currentIndex.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var sortMode by rememberSaveable { mutableStateOf(0) }

    val visible = sortIndexed(
        tracks.withIndex().filter {
            query.isBlank() ||
                it.value.title.contains(query, ignoreCase = true) ||
                it.value.artist.contains(query, ignoreCase = true)
        },
        sortMode
    )

    Column(modifier = modifier) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text(stringResource(R.string.search_label)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                0 to R.string.sort_title,
                1 to R.string.sort_artist,
                2 to R.string.sort_duration
            ).forEach { (mode, label) ->
                FilterChip(
                    selected = sortMode == mode,
                    onClick = { sortMode = mode },
                    label = { Text(stringResource(label)) }
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        if (!granted) {
            Text(stringResource(R.string.perm_needed))
        } else if (tracks.isEmpty()) {
            Text(stringResource(R.string.no_tracks))
        } else if (visible.isEmpty()) {
            Text(stringResource(R.string.nothing_found))
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(visible) { item ->
                TrackRow(
                    track = item.value,
                    selected = item.index == currentIndex,
                    onClick = { playTrack(vm, item.index, item.value) },
                    onLongClick = { onLongPress(item.value.id) }
                )
            }
        }
    }
}

@Composable
private fun PlaylistsSection(vm: PlayerViewModel, tracks: List<Track>, modifier: Modifier) {
    val playlists by vm.playlists.collectAsState(initial = emptyList())
    var openId by rememberSaveable { mutableStateOf(-1L) }
    var newName by rememberSaveable { mutableStateOf("") }
    val openPlaylist = playlists.firstOrNull { it.id == openId }

    Column(modifier = modifier) {
        if (openPlaylist == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text(stringResource(R.string.new_playlist)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Button(onClick = {
                    if (newName.isNotBlank()) {
                        vm.createPlaylist(newName)
                        DevLog.add("Создан плейлист: ${newName.trim()}")
                        newName = ""
                    }
                }) { Text(stringResource(R.string.create)) }
            }

            Spacer(Modifier.height(12.dp))

            if (playlists.isEmpty()) {
                Text(stringResource(R.string.playlists_empty))
            }

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(playlists) { pl ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlass(PlayerHolder.settings.glassEnabled, RoundedCornerShape(20.dp))
                            .pressScale()
                            .clickable { openId = pl.id }
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = pl.name,
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text("›")
                    }
                }
            }
        } else {
            PlaylistDetail(
                vm = vm,
                playlist = openPlaylist,
                tracks = tracks,
                onBack = { openId = -1L }
            )
        }
    }
}

@Composable
private fun PlaylistDetail(
    vm: PlayerViewModel,
    playlist: PlaylistEntity,
    tracks: List<Track>,
    onBack: () -> Unit
) {
    val ids by remember(playlist.id) { vm.playlistTrackIds(playlist.id) }
        .collectAsState(initial = emptyList())
    val currentIndex by vm.currentIndex.collectAsState()

    val entries = ids.mapNotNull { id ->
        tracks.withIndex().firstOrNull { it.value.id == id }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text(stringResource(R.string.back_arrow)) }
            Text(
                text = playlist.name,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = {
                vm.deletePlaylist(playlist.id)
                DevLog.add("Удалён плейлист: ${playlist.name}")
                onBack()
            }) { Text(stringResource(R.string.delete)) }
        }

        Text(stringResource(R.string.track_count, entries.size), style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(8.dp))

        if (entries.isEmpty()) {
            Text(stringResource(R.string.playlist_empty_hint))
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(entries) { item ->
                Column {
                    TrackRow(
                        track = item.value,
                        selected = item.index == currentIndex,
                        onClick = { playTrack(vm, item.index, item.value) }
                    )
                    TextButton(onClick = {
                        vm.removeFromPlaylist(playlist.id, item.value.id)
                    }) { Text(stringResource(R.string.remove_from_playlist)) }
                }
            }
        }
    }
}

@Composable
private fun AddToPlaylistDialog(vm: PlayerViewModel, trackId: Long, onDismiss: () -> Unit) {
    val playlists by vm.playlists.collectAsState(initial = emptyList())
    var newName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_to_playlist_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (playlists.isEmpty()) {
                    Text(stringResource(R.string.no_playlists_add))
                }
                playlists.forEach { pl ->
                    OutlinedButton(
                        onClick = {
                            vm.addToPlaylist(pl.id, trackId)
                            DevLog.add("Добавлено в плейлист: ${pl.name}")
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(pl.name) }
                }
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text(stringResource(R.string.new_playlist)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                TextButton(onClick = {
                    if (newName.isNotBlank()) {
                        vm.createPlaylistAndAdd(newName, trackId)
                        DevLog.add("Создан плейлист: ${newName.trim()}")
                        onDismiss()
                    }
                }) { Text(stringResource(R.string.create_and_add)) }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        }
    )
}

@Composable
private fun StatsSection(vm: PlayerViewModel, modifier: Modifier) {
    val stats by vm.stats.collectAsState()
    val glass = PlayerHolder.settings.glassEnabled

    LaunchedEffect(Unit) { vm.loadStats() }

    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val s = stats
        if (s == null) {
            Text(stringResource(R.string.stats_loading))
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(glass, RoundedCornerShape(20.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(stringResource(R.string.stats_total, s.totalPlays))
                Text(stringResource(R.string.stats_week, s.weekPlays))
            }

            Text(stringResource(R.string.stats_top_tracks), style = MaterialTheme.typography.titleMedium)
            if (s.topTracks.isEmpty()) {
                Text(stringResource(R.string.stats_no_data_tracks), style = MaterialTheme.typography.bodySmall)
            }
            s.topTracks.forEachIndexed { i, pair ->
                Text("${i + 1}. ${pair.first} — ${pair.second}")
            }

            Text(stringResource(R.string.stats_top_artists), style = MaterialTheme.typography.titleMedium)
            if (s.topArtists.isEmpty()) {
                Text(stringResource(R.string.stats_no_data), style = MaterialTheme.typography.bodySmall)
            }
            s.topArtists.forEachIndexed { i, pair ->
                Text("${i + 1}. ${pair.first} — ${pair.second}")
            }

            OutlinedButton(
                onClick = {
                    vm.clearStats()
                    DevLog.add("Статистика очищена")
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.stats_clear)) }
        }
    }
}

@Composable
private fun FavoritesTab(vm: PlayerViewModel) {
    val tracks by vm.tracks.collectAsState()
    val favIds by FavoritesStore.ids.collectAsState()
    val currentIndex by vm.currentIndex.collectAsState()
    val favorites = tracks.withIndex().filter { favIds.contains(it.value.id.toString()) }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text(stringResource(R.string.fav_title), style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(12.dp))

        if (favorites.isEmpty()) {
            Text(stringResource(R.string.fav_empty))
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(favorites) { item ->
                TrackRow(
                    track = item.value,
                    selected = item.index == currentIndex,
                    onClick = { playTrack(vm, item.index, item.value) }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TrackRow(
    track: Track,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val glass = PlayerHolder.settings.glassEnabled
    val explicitIds by ExplicitStore.ids.collectAsState()
    val isExplicit = explicitIds.contains(track.id.toString())

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(glass, RoundedCornerShape(20.dp))
            .fadeSlideIn()
            .pressScale()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (isExplicit) {
            Spacer(Modifier.width(8.dp))
            ExplicitBadge()
        }
    }
}

@Composable
private fun ExplicitBadge() {
    Box(
        modifier = Modifier
            .border(1.dp, MaterialTheme.colorScheme.onSurfaceVariant, RoundedCornerShape(4.dp))
            .padding(horizontal = 4.dp, vertical = 1.dp)
    ) {
        Text(
            text = "E",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun MiniPlayer(vm: PlayerViewModel, onOpen: () -> Unit) {
    val tracks by vm.tracks.collectAsState()
    val currentIndex by vm.currentIndex.collectAsState()
    val isPlaying by vm.isPlaying.collectAsState()
    var dragTotal by remember { mutableFloatStateOf(0f) }
    val track = tracks.getOrNull(currentIndex) ?: return
    val glass = PlayerHolder.settings.glassEnabled

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .liquidGlass(glass, RoundedCornerShape(20.dp))
            // Свайп влево — следующий трек, вправо — предыдущий
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { dragTotal = 0f },
                    onDragEnd = {
                        if (dragTotal < -100f) {
                            vm.next()
                            DevLog.add("Свайп: следующий трек")
                        } else if (dragTotal > 100f) {
                            vm.previous()
                            DevLog.add("Свайп: предыдущий трек")
                        }
                    },
                    onDragCancel = { dragTotal = 0f },
                    onHorizontalDrag = { change, amount ->
                        change.consume()
                        dragTotal += amount
                    }
                )
            }
            .pressScale()
            .clickable(onClick = onOpen)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        TextButton(onClick = { vm.togglePlayPause() }) {
            Text(if (isPlaying) stringResource(R.string.btn_pause) else stringResource(R.string.btn_play))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FullPlayerSheet(vm: PlayerViewModel, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        FullPlayerContent(vm)
    }
}

@Composable
private fun FullPlayerContent(vm: PlayerViewModel) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val tracks by vm.tracks.collectAsState()
    val currentIndex by vm.currentIndex.collectAsState()
    val isPlaying by vm.isPlaying.collectAsState()
    val shuffle by vm.shuffle.collectAsState()
    val repeatOne by vm.repeatOne.collectAsState()
    val speed by vm.speed.collectAsState()
    val favIds by FavoritesStore.ids.collectAsState()
    val explicitIds by ExplicitStore.ids.collectAsState()
    val sleepEnd by PlayerHolder.sleepEnd.collectAsState()
    val track = tracks.getOrNull(currentIndex)
    val glass = PlayerHolder.settings.glassEnabled
    val liked = track != null && favIds.contains(track.id.toString())
    val isExplicit = track != null && explicitIds.contains(track.id.toString())

    // Короткая вибрация при нажатии
    fun tick() = haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)

    // Пульсация значка: дыхание при воспроизведении, плавная остановка на паузе
    val breath = rememberInfiniteTransition(label = "breath")
    val breathPhase by breath.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathPhase"
    )
    val breathAmount by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = tween(400),
        label = "breathAmount"
    )
    val logoScale = 1f + 0.04f * breathPhase * breathAmount

    var duration by remember { mutableLongStateOf(0L) }
    var dragging by remember { mutableStateOf(false) }
    var sliderValue by remember { mutableFloatStateOf(0f) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showAdd by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            if (!dragging) {
                sliderValue = vm.player.currentPosition.toFloat()
            }
            duration = max(vm.player.duration, 0L)
            now = System.currentTimeMillis()
            delay(300)
        }
    }

    val rangeMax = max(duration, 1L).toFloat()
    val sleepMinutesLeft = sleepEnd?.let { ((it - now) / 60_000L).coerceAtLeast(0L) + 1 }
    val sleepText = if (sleepMinutesLeft != null) {
        stringResource(R.string.sleep_remaining, sleepMinutesLeft.toInt())
    } else {
        stringResource(R.string.sleep_off)
    }

    val nextIdx = remember(currentIndex, shuffle) { vm.nextIndex() }
    val nextTrack = tracks.getOrNull(nextIdx)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(200.dp)
                .graphicsLayer {
                    scaleX = logoScale
                    scaleY = logoScale
                }
                .liquidGlass(glass, RoundedCornerShape(40.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "♫",
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }

        Spacer(Modifier.height(12.dp))

        Text(
            text = track?.title ?: stringResource(R.string.player_nothing),
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = track?.artist ?: "—",
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Slider(
            value = sliderValue.coerceIn(0f, rangeMax),
            onValueChange = {
                dragging = true
                sliderValue = it
            },
            onValueChangeFinished = {
                vm.seekTo(sliderValue.toLong())
                dragging = false
            },
            valueRange = 0f..rangeMax,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(formatTime(sliderValue.toLong()))
            Text(formatTime(duration))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(onClick = { tick(); vm.previous() }) { Text(stringResource(R.string.btn_prev)) }
            Button(onClick = { tick(); vm.togglePlayPause() }) {
                Text(if (isPlaying) stringResource(R.string.btn_pause) else stringResource(R.string.btn_play))
            }
            Button(onClick = { tick(); vm.next() }) { Text(stringResource(R.string.btn_next)) }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { tick(); vm.toggleRepeat() }) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_repeat),
                    contentDescription = stringResource(R.string.cd_repeat),
                    tint = if (repeatOne) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = { tick(); vm.toggleShuffle() }) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_shuffle),
                    contentDescription = stringResource(R.string.cd_shuffle),
                    tint = if (shuffle) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                enabled = track != null,
                onClick = {
                    track?.let {
                        tick()
                        FavoritesStore.toggle(it.id)
                        DevLog.add(if (liked) "Убрано из избранного: ${it.title}" else "В избранное: ${it.title}")
                    }
                }
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_heart),
                    contentDescription = stringResource(R.string.cd_like),
                    tint = if (liked) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                enabled = track != null,
                onClick = {
                    track?.let {
                        tick()
                        shareTrack(context, it)
                    }
                }
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_share),
                    contentDescription = stringResource(R.string.cd_share),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = isExplicit,
                enabled = track != null,
                onClick = {
                    track?.let {
                        tick()
                        ExplicitStore.toggle(it.id)
                    }
                },
                label = { Text(stringResource(R.string.explicit_chip)) }
            )
            OutlinedButton(
                enabled = track != null,
                onClick = { tick(); showAdd = true }
            ) { Text(stringResource(R.string.add_to_playlist_btn)) }
        }

        if (showAdd && track != null) {
            AddToPlaylistDialog(vm = vm, trackId = track.id, onDismiss = { showAdd = false })
        }

        Spacer(Modifier.height(8.dp))

        Text(
            stringResource(R.string.speed_label, "%.2f".format(speed)),
            style = MaterialTheme.typography.bodyMedium
        )
        Slider(
            value = speed,
            onValueChange = { vm.setSpeed(it) },
            valueRange = 0.5f..2f,
            steps = 5,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedButton(onClick = { tick(); vm.setSpeed(1f) }) { Text(stringResource(R.string.normal_speed)) }

        Spacer(Modifier.height(8.dp))

        Text(stringResource(R.string.up_next), style = MaterialTheme.typography.titleMedium)
        if (shuffle) {
            if (nextTrack == null) {
                Text(stringResource(R.string.last_track), style = MaterialTheme.typography.bodySmall)
            } else {
                Text(stringResource(R.string.shuffle_next), style = MaterialTheme.typography.bodySmall)
                TrackRow(
                    track = nextTrack,
                    selected = false,
                    onClick = { tick(); vm.jumpTo(nextIdx) }
                )
            }
        } else {
            val after = if (currentIndex >= 0) {
                tracks.withIndex().drop(currentIndex + 1).take(10)
            } else {
                emptyList()
            }
            if (after.isEmpty()) {
                Text(stringResource(R.string.no_more_tracks), style = MaterialTheme.typography.bodySmall)
            } else {
                after.forEach { item ->
                    TrackRow(
                        track = item.value,
                        selected = false,
                        onClick = { tick(); vm.jumpTo(item.index) }
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        Text(sleepText, style = MaterialTheme.typography.bodyMedium)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            OutlinedButton(onClick = { tick(); startTimer(15) }) {
                Text(stringResource(R.string.sleep_min_btn, 15))
            }
            OutlinedButton(onClick = { tick(); startTimer(30) }) {
                Text(stringResource(R.string.sleep_min_btn, 30))
            }
            OutlinedButton(onClick = { tick(); startTimer(60) }) {
                Text(stringResource(R.string.sleep_min_btn, 60))
            }
            OutlinedButton(onClick = {
                tick()
                PlayerHolder.cancelSleepTimer()
                DevLog.add("Таймер сна выключен")
            }) { Text(stringResource(R.string.sleep_off_btn)) }
        }
        Spacer(Modifier.height(16.dp))
    }
}

private fun shareTrack(context: Context, track: Track) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "audio/*"
        putExtra(Intent.EXTRA_STREAM, track.uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, context.getString(R.string.share_chooser)))
}

@Composable
private fun EqualizerTab() {
    val info by PlayerHolder.eqState.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(stringResource(R.string.eq_title), style = MaterialTheme.typography.headlineMedium)

        val eq = info
        if (eq == null) {
            Text(stringResource(R.string.eq_unavailable))
        } else {
            EqualizerControls(eq)
        }
    }
}

@Composable
private fun EqualizerControls(eq: EqInfo) {
    val glass = PlayerHolder.settings.glassEnabled

    SettingRow(title = stringResource(R.string.eq_enabled), checked = eq.enabled) {
        PlayerHolder.setEnabled(it)
    }

    Text(stringResource(R.string.presets), style = MaterialTheme.typography.titleMedium)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        eq.presetNames.forEachIndexed { index, name ->
            OutlinedButton(onClick = { PlayerHolder.usePreset(index) }) {
                Text(name)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(glass, RoundedCornerShape(24.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        eq.centersHz.forEachIndexed { index, hz ->
            val level = eq.levels.getOrElse(index) { 0 }
            Text("${formatHz(hz)}: ${formatDb(level)}")
            Slider(
                value = level.toFloat(),
                onValueChange = { PlayerHolder.setBand(index, it.toInt()) },
                valueRange = eq.minLevel.toFloat()..eq.maxLevel.toFloat(),
                enabled = eq.enabled
            )
        }
    }
}

@Composable
private fun SettingsTab(vm: PlayerViewModel) {
    val context = LocalContext.current
    val settings = PlayerHolder.settings
    var showDev by rememberSaveable { mutableStateOf(false) }
    var versionTaps by remember { mutableIntStateOf(0) }

    if (showDev && settings.devUnlocked) {
        DevPanel(vm = vm, onBack = { showDev = false })
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineMedium)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(settings.glassEnabled, RoundedCornerShape(24.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(stringResource(R.string.theme), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    0 to R.string.theme_system,
                    1 to R.string.theme_light,
                    2 to R.string.theme_dark
                ).forEach { (mode, label) ->
                    FilterChip(
                        selected = settings.themeMode == mode,
                        onClick = { settings.setThemeMode(mode) },
                        label = { Text(stringResource(label)) }
                    )
                }
            }
        }

        SettingRow(
            title = stringResource(R.string.material_you),
            checked = settings.dynamicColor
        ) { settings.setDynamicColor(it) }

        SettingRow(
            title = stringResource(R.string.glass_effect),
            checked = settings.glassEnabled
        ) { settings.setGlass(it) }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(settings.glassEnabled, RoundedCornerShape(24.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                stringResource(R.string.glass_transparency, (settings.glassAlpha * 100).toInt()),
                style = MaterialTheme.typography.titleMedium
            )
            Slider(
                value = settings.glassAlpha,
                onValueChange = { settings.setGlassAlpha(it) },
                valueRange = 0f..1f,
                enabled = settings.glassEnabled
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(settings.glassEnabled, RoundedCornerShape(24.dp))
                .clickable(onClick = {
                    versionTaps++
                    if (versionTaps >= 7 && !settings.devUnlocked) {
                        settings.setDevUnlocked(true)
                        DevLog.add("Панель разработчика открыта")
                        Toast.makeText(
                            context,
                            context.getString(R.string.dev_panel_opened),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                })
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(stringResource(R.string.version), style = MaterialTheme.typography.titleMedium)
            Text(appVersion(context), style = MaterialTheme.typography.bodyMedium)
            if (!settings.devUnlocked) {
                Text(
                    stringResource(R.string.version_hint),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        if (settings.devUnlocked) {
            OutlinedButton(
                onClick = { showDev = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.dev_panel_btn))
            }
        }
    }
}

@Composable
private fun DevPanel(vm: PlayerViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val settings = PlayerHolder.settings
    val tracks by vm.tracks.collectAsState()
    val favIds by FavoritesStore.ids.collectAsState()
    val explicitIds by ExplicitStore.ids.collectAsState()
    val eq by PlayerHolder.eqState.collectAsState()
    val logs by DevLog.entries.collectAsState()

    val runtime = Runtime.getRuntime()
    val usedMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024)
    val maxMb = runtime.maxMemory() / (1024 * 1024)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(stringResource(R.string.dev_title), style = MaterialTheme.typography.headlineMedium)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(settings.glassEnabled, RoundedCornerShape(24.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            InfoLine(stringResource(R.string.dev_device), "${Build.MANUFACTURER} ${Build.MODEL}")
            InfoLine(stringResource(R.string.dev_android), "${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            InfoLine(stringResource(R.string.dev_app_version), appVersion(context))
            InfoLine(stringResource(R.string.dev_tracks_found), tracks.size.toString())
            InfoLine(stringResource(R.string.dev_in_favorites), favIds.size.toString())
            InfoLine(stringResource(R.string.dev_marked_e), explicitIds.size.toString())
            InfoLine(
                stringResource(R.string.dev_eq),
                if (eq == null) stringResource(R.string.dev_eq_unavailable)
                else stringResource(R.string.dev_eq_available)
            )
            InfoLine(stringResource(R.string.dev_memory), "$usedMb / $maxMb МБ")
        }

        Text(stringResource(R.string.dev_log), style = MaterialTheme.typography.titleMedium)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(settings.glassEnabled, RoundedCornerShape(24.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (logs.isEmpty()) {
                Text(stringResource(R.string.dev_log_empty), style = MaterialTheme.typography.bodySmall)
            }
            logs.forEach { line ->
                Text(line, style = MaterialTheme.typography.bodySmall)
            }
        }

        OutlinedButton(
            onClick = { DevLog.clear() },
            modifier = Modifier.fillMaxWidth()
        ) { Text(stringResource(R.string.dev_clear_log)) }

        OutlinedButton(
            onClick = {
                FavoritesStore.clearAll()
                DevLog.add("Избранное очищено")
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text(stringResource(R.string.dev_clear_favorites)) }

        OutlinedButton(
            onClick = {
                settings.reset()
                DevLog.add("Настройки сброшены")
                Toast.makeText(
                    context,
                    context.getString(R.string.settings_reset_done),
                    Toast.LENGTH_SHORT
                ).show()
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text(stringResource(R.string.dev_reset_settings)) }

        Button(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth()
        ) { Text(stringResource(R.string.back_btn)) }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun appVersion(context: Context): String = try {
    context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
} catch (e: Exception) {
    "?"
}

@Composable
private fun SettingRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val glass = PlayerHolder.settings.glassEnabled
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(glass, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

private fun formatTime(ms: Long): String {
    val totalSeconds = ms.coerceAtLeast(0L) / 1000
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}

private fun formatHz(hz: Int): String =
    if (hz >= 1000) "${hz / 1000} kHz" else "$hz Hz"

private fun formatDb(levelMb: Int): String =
    "%.1f dB".format(levelMb / 100f)
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import kotlin.math.max

@Composable
fun PlayerScreen(vm: PlayerViewModel = viewModel()) {
    val settings = PlayerHolder.settings
    MyPlayerTheme(themeMode = settings.themeMode, dynamic = settings.dynamicColor) {
        MainContent(vm)
    }
}

@Composable
private fun MainContent(vm: PlayerViewModel) {
    val context = LocalContext.current
    val audioPermission = if (Build.VERSION.SDK_INT >= 33) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
        )
    }

    val audioLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { result ->
        granted = result
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        if (!granted) audioLauncher.launch(audioPermission)
    }

    LaunchedEffect(granted) {
        if (granted) {
            vm.loadTracks()
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    var tab by rememberSaveable { mutableStateOf(0) }
    var showFull by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        bottomBar = {
            Column {
                MiniPlayer(vm = vm, onOpen = { showFull = true })
                NavigationBar {
                    NavigationBarItem(
                        selected = tab == 0,
                        onClick = { tab = 0 },
                        icon = { Text("♫") },
                        label = { Text(stringResource(R.string.nav_tracks)) }
                    )
                    NavigationBarItem(
                        selected = tab == 1,
                        onClick = { tab = 1 },
                        icon = { Text("♥") },
                        label = { Text(stringResource(R.string.nav_favorites)) }
                    )
                    NavigationBarItem(
                        selected = tab == 2,
                        onClick = { tab = 2 },
                        icon = { Text("EQ") },
                        label = { Text(stringResource(R.string.nav_equalizer)) }
                    )
                    NavigationBarItem(
                        selected = tab == 3,
                        onClick = { tab = 3 },
                        icon = { Text("⚙") },
                        label = { Text(stringResource(R.string.nav_settings)) }
                    )
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .glassBackdrop()
        ) {
            Crossfade(targetState = tab, label = "tabs") { t ->
                when (t) {
                    0 -> LibraryTab(vm, granted)
                    1 -> FavoritesTab(vm)
                    2 -> EqualizerTab()
                    else -> SettingsTab(vm)
                }
            }
        }
    }

    if (showFull) {
        FullPlayerSheet(vm = vm, onDismiss = { showFull = false })
    }
}

private fun playTrack(vm: PlayerViewModel, index: Int, track: Track) {
    vm.playAt(index)
    DevLog.add("Играет: ${track.title}")
}

private fun startTimer(minutes: Int) {
    PlayerHolder.startSleepTimer(minutes)
    DevLog.add("Таймер сна: $minutes мин")
}

// Сортировка: 0 — по названию, 1 — по исполнителю, 2 — по длительности
private fun sortIndexed(list: List<IndexedValue<Track>>, mode: Int): List<IndexedValue<Track>> =
    when (mode) {
        1 -> list.sortedBy { it.value.artist.lowercase() }
        2 -> list.sortedBy { it.value.durationMs }
        else -> list.sortedBy { it.value.title.lowercase() }
    }

@Composable
private fun LibraryTab(vm: PlayerViewModel, granted: Boolean) {
    val tracks by vm.tracks.collectAsState()
    var mode by rememberSaveable { mutableStateOf(0) }
    var pickTrackId by rememberSaveable { mutableStateOf(-1L) }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text(stringResource(R.string.library_title), style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                0 to R.string.mode_tracks,
                1 to R.string.mode_playlists,
                2 to R.string.mode_stats
            ).forEach { (m, label) ->
                FilterChip(
                    selected = mode == m,
                    onClick = { mode = m },
                    label = { Text(stringResource(label)) }
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        when (mode) {
            0 -> TracksSection(
                vm = vm,
                tracks = tracks,
                granted = granted,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                onLongPress = { pickTrackId = it }
            )
            1 -> PlaylistsSection(
                vm = vm,
                tracks = tracks,
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
            else -> StatsSection(
                vm = vm,
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
        }
    }

    if (pickTrackId >= 0L) {
        AddToPlaylistDialog(vm = vm, trackId = pickTrackId, onDismiss = { pickTrackId = -1L })
    }
}

@Composable
private fun TracksSection(
    vm: PlayerViewModel,
    tracks: List<Track>,
    granted: Boolean,
    modifier: Modifier,
    onLongPress: (Long) -> Unit
) {
    val currentIndex by vm.currentIndex.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var sortMode by rememberSaveable { mutableStateOf(0) }

    val visible = sortIndexed(
        tracks.withIndex().filter {
            query.isBlank() ||
                it.value.title.contains(query, ignoreCase = true) ||
                it.value.artist.contains(query, ignoreCase = true)
        },
        sortMode
    )

    Column(modifier = modifier) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text(stringResource(R.string.search_label)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                0 to R.string.sort_title,
                1 to R.string.sort_artist,
                2 to R.string.sort_duration
            ).forEach { (mode, label) ->
                FilterChip(
                    selected = sortMode == mode,
                    onClick = { sortMode = mode },
                    label = { Text(stringResource(label)) }
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        if (!granted) {
            Text(stringResource(R.string.perm_needed))
        } else if (tracks.isEmpty()) {
            Text(stringResource(R.string.no_tracks))
        } else if (visible.isEmpty()) {
            Text(stringResource(R.string.nothing_found))
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(visible) { item ->
                TrackRow(
                    track = item.value,
                    selected = item.index == currentIndex,
                    onClick = { playTrack(vm, item.index, item.value) },
                    onLongClick = { onLongPress(item.value.id) }
                )
            }
        }
    }
}

@Composable
private fun PlaylistsSection(vm: PlayerViewModel, tracks: List<Track>, modifier: Modifier) {
    val playlists by vm.playlists.collectAsState(initial = emptyList())
    var openId by rememberSaveable { mutableStateOf(-1L) }
    var newName by rememberSaveable { mutableStateOf("") }
    val openPlaylist = playlists.firstOrNull { it.id == openId }

    Column(modifier = modifier) {
        if (openPlaylist == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text(stringResource(R.string.new_playlist)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Button(onClick = {
                    if (newName.isNotBlank()) {
                        vm.createPlaylist(newName)
                        DevLog.add("Создан плейлист: ${newName.trim()}")
                        newName = ""
                    }
                }) { Text(stringResource(R.string.create)) }
            }

            Spacer(Modifier.height(12.dp))

            if (playlists.isEmpty()) {
                Text(stringResource(R.string.playlists_empty))
            }

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(playlists) { pl ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlass(PlayerHolder.settings.glassEnabled, RoundedCornerShape(20.dp))
                            .pressScale()
                            .clickable { openId = pl.id }
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = pl.name,
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text("›")
                    }
                }
            }
        } else {
            PlaylistDetail(
                vm = vm,
                playlist = openPlaylist,
                tracks = tracks,
                onBack = { openId = -1L }
            )
        }
    }
}

@Composable
private fun PlaylistDetail(
    vm: PlayerViewModel,
    playlist: PlaylistEntity,
    tracks: List<Track>,
    onBack: () -> Unit
) {
    val ids by remember(playlist.id) { vm.playlistTrackIds(playlist.id) }
        .collectAsState(initial = emptyList())
    val currentIndex by vm.currentIndex.collectAsState()

    val entries = ids.mapNotNull { id ->
        tracks.withIndex().firstOrNull { it.value.id == id }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text(stringResource(R.string.back_arrow)) }
            Text(
                text = playlist.name,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = {
                vm.deletePlaylist(playlist.id)
                DevLog.add("Удалён плейлист: ${playlist.name}")
                onBack()
            }) { Text(stringResource(R.string.delete)) }
        }

        Text(stringResource(R.string.track_count, entries.size), style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(8.dp))

        if (entries.isEmpty()) {
            Text(stringResource(R.string.playlist_empty_hint))
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(entries) { item ->
                Column {
                    TrackRow(
                        track = item.value,
                        selected = item.index == currentIndex,
                        onClick = { playTrack(vm, item.index, item.value) }
                    )
                    TextButton(onClick = {
                        vm.removeFromPlaylist(playlist.id, item.value.id)
                    }) { Text(stringResource(R.string.remove_from_playlist)) }
                }
            }
        }
    }
}

@Composable
private fun AddToPlaylistDialog(vm: PlayerViewModel, trackId: Long, onDismiss: () -> Unit) {
    val playlists by vm.playlists.collectAsState(initial = emptyList())
    var newName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_to_playlist_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (playlists.isEmpty()) {
                    Text(stringResource(R.string.no_playlists_add))
                }
                playlists.forEach { pl ->
                    OutlinedButton(
                        onClick = {
                            vm.addToPlaylist(pl.id, trackId)
                            DevLog.add("Добавлено в плейлист: ${pl.name}")
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(pl.name) }
                }
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text(stringResource(R.string.new_playlist)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                TextButton(onClick = {
                    if (newName.isNotBlank()) {
                        vm.createPlaylistAndAdd(newName, trackId)
                        DevLog.add("Создан плейлист: ${newName.trim()}")
                        onDismiss()
                    }
                }) { Text(stringResource(R.string.create_and_add)) }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        }
    )
}

@Composable
private fun StatsSection(vm: PlayerViewModel, modifier: Modifier) {
    val stats by vm.stats.collectAsState()
    val glass = PlayerHolder.settings.glassEnabled

    LaunchedEffect(Unit) { vm.loadStats() }

    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val s = stats
        if (s == null) {
            Text(stringResource(R.string.stats_loading))
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(glass, RoundedCornerShape(20.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(stringResource(R.string.stats_total, s.totalPlays))
                Text(stringResource(R.string.stats_week, s.weekPlays))
            }

            Text(stringResource(R.string.stats_top_tracks), style = MaterialTheme.typography.titleMedium)
            if (s.topTracks.isEmpty()) {
                Text(stringResource(R.string.stats_no_data_tracks), style = MaterialTheme.typography.bodySmall)
            }
            s.topTracks.forEachIndexed { i, pair ->
                Text("${i + 1}. ${pair.first} — ${pair.second}")
            }

            Text(stringResource(R.string.stats_top_artists), style = MaterialTheme.typography.titleMedium)
            if (s.topArtists.isEmpty()) {
                Text(stringResource(R.string.stats_no_data), style = MaterialTheme.typography.bodySmall)
            }
            s.topArtists.forEachIndexed { i, pair ->
                Text("${i + 1}. ${pair.first} — ${pair.second}")
            }

            OutlinedButton(
                onClick = {
                    vm.clearStats()
                    DevLog.add("Статистика очищена")
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.stats_clear)) }
        }
    }
}

@Composable
private fun FavoritesTab(vm: PlayerViewModel) {
    val tracks by vm.tracks.collectAsState()
    val favIds by FavoritesStore.ids.collectAsState()
    val currentIndex by vm.currentIndex.collectAsState()
    val favorites = tracks.withIndex().filter { favIds.contains(it.value.id.toString()) }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text(stringResource(R.string.fav_title), style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(12.dp))

        if (favorites.isEmpty()) {
            Text(stringResource(R.string.fav_empty))
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(favorites) { item ->
                TrackRow(
                    track = item.value,
                    selected = item.index == currentIndex,
                    onClick = { playTrack(vm, item.index, item.value) }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TrackRow(
    track: Track,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val glass = PlayerHolder.settings.glassEnabled
    val explicitIds by ExplicitStore.ids.collectAsState()
    val isExplicit = explicitIds.contains(track.id.toString())

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(glass, RoundedCornerShape(20.dp))
            .fadeSlideIn()
            .pressScale()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (isExplicit) {
            Spacer(Modifier.width(8.dp))
            ExplicitBadge()
        }
    }
}

@Composable
private fun ExplicitBadge() {
    Box(
        modifier = Modifier
            .border(1.dp, MaterialTheme.colorScheme.onSurfaceVariant, RoundedCornerShape(4.dp))
            .padding(horizontal = 4.dp, vertical = 1.dp)
    ) {
        Text(
            text = "E",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun MiniPlayer(vm: PlayerViewModel, onOpen: () -> Unit) {
    val tracks by vm.tracks.collectAsState()
    val currentIndex by vm.currentIndex.collectAsState()
    val isPlaying by vm.isPlaying.collectAsState()
    var dragTotal by remember { mutableFloatStateOf(0f) }
    val track = tracks.getOrNull(currentIndex) ?: return
    val glass = PlayerHolder.settings.glassEnabled

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .liquidGlass(glass, RoundedCornerShape(20.dp))
            // Свайп влево — следующий трек, вправо — предыдущий
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { dragTotal = 0f },
                    onDragEnd = {
                        if (dragTotal < -100f) {
                            vm.next()
                            DevLog.add("Свайп: следующий трек")
                        } else if (dragTotal > 100f) {
                            vm.previous()
                            DevLog.add("Свайп: предыдущий трек")
                        }
                    },
                    onDragCancel = { dragTotal = 0f },
                    onHorizontalDrag = { change, amount ->
                        change.consume()
                        dragTotal += amount
                    }
                )
            }
            .pressScale()
            .clickable(onClick = onOpen)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        TextButton(onClick = { vm.togglePlayPause() }) {
            Text(if (isPlaying) stringResource(R.string.btn_pause) else stringResource(R.string.btn_play))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FullPlayerSheet(vm: PlayerViewModel, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        FullPlayerContent(vm)
    }
}

@Composable
private fun FullPlayerContent(vm: PlayerViewModel) {
    val context = LocalContext.current
    val tracks by vm.tracks.collectAsState()
    val currentIndex by vm.currentIndex.collectAsState()
    val isPlaying by vm.isPlaying.collectAsState()
    val shuffle by vm.shuffle.collectAsState()
    val repeatOne by vm.repeatOne.collectAsState()
    val speed by vm.speed.collectAsState()
    val favIds by FavoritesStore.ids.collectAsState()
    val explicitIds by ExplicitStore.ids.collectAsState()
    val sleepEnd by PlayerHolder.sleepEnd.collectAsState()
    val track = tracks.getOrNull(currentIndex)
    val glass = PlayerHolder.settings.glassEnabled
    val liked = track != null && favIds.contains(track.id.toString())
    val isExplicit = track != null && explicitIds.contains(track.id.toString())

    var duration by remember { mutableLongStateOf(0L) }
    var dragging by remember { mutableStateOf(false) }
    var sliderValue by remember { mutableFloatStateOf(0f) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showAdd by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            if (!dragging) {
                sliderValue = vm.player.currentPosition.toFloat()
            }
            duration = max(vm.player.duration, 0L)
            now = System.currentTimeMillis()
            delay(300)
        }
    }

    val rangeMax = max(duration, 1L).toFloat()
    val sleepMinutesLeft = sleepEnd?.let { ((it - now) / 60_000L).coerceAtLeast(0L) + 1 }
    val sleepText = if (sleepMinutesLeft != null) {
        stringResource(R.string.sleep_remaining, sleepMinutesLeft.toInt())
    } else {
        stringResource(R.string.sleep_off)
    }

    val nextIdx = remember(currentIndex, shuffle) { vm.nextIndex() }
    val nextTrack = tracks.getOrNull(nextIdx)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(200.dp)
                .liquidGlass(glass, RoundedCornerShape(40.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "♫",
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }

        Spacer(Modifier.height(12.dp))

        Text(
            text = track?.title ?: stringResource(R.string.player_nothing),
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = track?.artist ?: "—",
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Slider(
            value = sliderValue.coerceIn(0f, rangeMax),
            onValueChange = {
                dragging = true
                sliderValue = it
            },
            onValueChangeFinished = {
                vm.seekTo(sliderValue.toLong())
                dragging = false
            },
            valueRange = 0f..rangeMax,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(formatTime(sliderValue.toLong()))
            Text(formatTime(duration))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(onClick = { vm.previous() }) { Text(stringResource(R.string.btn_prev)) }
            Button(onClick = { vm.togglePlayPause() }) {
                Text(if (isPlaying) stringResource(R.string.btn_pause) else stringResource(R.string.btn_play))
            }
            Button(onClick = { vm.next() }) { Text(stringResource(R.string.btn_next)) }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { vm.toggleRepeat() }) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_repeat),
                    contentDescription = stringResource(R.string.cd_repeat),
                    tint = if (repeatOne) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = { vm.toggleShuffle() }) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_shuffle),
                    contentDescription = stringResource(R.string.cd_shuffle),
                    tint = if (shuffle) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                enabled = track != null,
                onClick = {
                    track?.let {
                        FavoritesStore.toggle(it.id)
                        DevLog.add(if (liked) "Убрано из избранного: ${it.title}" else "В избранное: ${it.title}")
                    }
                }
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_heart),
                    contentDescription = stringResource(R.string.cd_like),
                    tint = if (liked) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                enabled = track != null,
                onClick = { track?.let { shareTrack(context, it) } }
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_share),
                    contentDescription = stringResource(R.string.cd_share),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = isExplicit,
                enabled = track != null,
                onClick = { track?.let { ExplicitStore.toggle(it.id) } },
                label = { Text(stringResource(R.string.explicit_chip)) }
            )
            OutlinedButton(
                enabled = track != null,
                onClick = { showAdd = true }
            ) { Text(stringResource(R.string.add_to_playlist_btn)) }
        }

        if (showAdd && track != null) {
            AddToPlaylistDialog(vm = vm, trackId = track.id, onDismiss = { showAdd = false })
        }

        Spacer(Modifier.height(8.dp))

        Text(
            stringResource(R.string.speed_label, "%.2f".format(speed)),
            style = MaterialTheme.typography.bodyMedium
        )
        Slider(
            value = speed,
            onValueChange = { vm.setSpeed(it) },
            valueRange = 0.5f..2f,
            steps = 5,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedButton(onClick = { vm.setSpeed(1f) }) { Text(stringResource(R.string.normal_speed)) }

        Spacer(Modifier.height(8.dp))

        Text(stringResource(R.string.up_next), style = MaterialTheme.typography.titleMedium)
        if (shuffle) {
            if (nextTrack == null) {
                Text(stringResource(R.string.last_track), style = MaterialTheme.typography.bodySmall)
            } else {
                Text(stringResource(R.string.shuffle_next), style = MaterialTheme.typography.bodySmall)
                TrackRow(
                    track = nextTrack,
                    selected = false,
                    onClick = { vm.jumpTo(nextIdx) }
                )
            }
        } else {
            val after = if (currentIndex >= 0) {
                tracks.withIndex().drop(currentIndex + 1).take(10)
            } else {
                emptyList()
            }
            if (after.isEmpty()) {
                Text(stringResource(R.string.no_more_tracks), style = MaterialTheme.typography.bodySmall)
            } else {
                after.forEach { item ->
                    TrackRow(
                        track = item.value,
                        selected = false,
                        onClick = { vm.jumpTo(item.index) }
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        Text(sleepText, style = MaterialTheme.typography.bodyMedium)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            OutlinedButton(onClick = { startTimer(15) }) {
                Text(stringResource(R.string.sleep_min_btn, 15))
            }
            OutlinedButton(onClick = { startTimer(30) }) {
                Text(stringResource(R.string.sleep_min_btn, 30))
            }
            OutlinedButton(onClick = { startTimer(60) }) {
                Text(stringResource(R.string.sleep_min_btn, 60))
            }
            OutlinedButton(onClick = {
                PlayerHolder.cancelSleepTimer()
                DevLog.add("Таймер сна выключен")
            }) { Text(stringResource(R.string.sleep_off_btn)) }
        }
        Spacer(Modifier.height(16.dp))
    }
}

private fun shareTrack(context: Context, track: Track) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "audio/*"
        putExtra(Intent.EXTRA_STREAM, track.uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, context.getString(R.string.share_chooser)))
}

@Composable
private fun EqualizerTab() {
    val info by PlayerHolder.eqState.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(stringResource(R.string.eq_title), style = MaterialTheme.typography.headlineMedium)

        val eq = info
        if (eq == null) {
            Text(stringResource(R.string.eq_unavailable))
        } else {
            EqualizerControls(eq)
        }
    }
}

@Composable
private fun EqualizerControls(eq: EqInfo) {
    val glass = PlayerHolder.settings.glassEnabled

    SettingRow(title = stringResource(R.string.eq_enabled), checked = eq.enabled) {
        PlayerHolder.setEnabled(it)
    }

    Text(stringResource(R.string.presets), style = MaterialTheme.typography.titleMedium)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        eq.presetNames.forEachIndexed { index, name ->
            OutlinedButton(onClick = { PlayerHolder.usePreset(index) }) {
                Text(name)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(glass, RoundedCornerShape(24.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        eq.centersHz.forEachIndexed { index, hz ->
            val level = eq.levels.getOrElse(index) { 0 }
            Text("${formatHz(hz)}: ${formatDb(level)}")
            Slider(
                value = level.toFloat(),
                onValueChange = { PlayerHolder.setBand(index, it.toInt()) },
                valueRange = eq.minLevel.toFloat()..eq.maxLevel.toFloat(),
                enabled = eq.enabled
            )
        }
    }
}

@Composable
private fun SettingsTab(vm: PlayerViewModel) {
    val context = LocalContext.current
    val settings = PlayerHolder.settings
    var showDev by rememberSaveable { mutableStateOf(false) }
    var versionTaps by remember { mutableIntStateOf(0) }

    if (showDev && settings.devUnlocked) {
        DevPanel(vm = vm, onBack = { showDev = false })
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineMedium)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(settings.glassEnabled, RoundedCornerShape(24.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(stringResource(R.string.theme), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    0 to R.string.theme_system,
                    1 to R.string.theme_light,
                    2 to R.string.theme_dark
                ).forEach { (mode, label) ->
                    FilterChip(
                        selected = settings.themeMode == mode,
                        onClick = { settings.setThemeMode(mode) },
                        label = { Text(stringResource(label)) }
                    )
                }
            }
        }

        SettingRow(
            title = stringResource(R.string.material_you),
            checked = settings.dynamicColor
        ) { settings.setDynamicColor(it) }

        SettingRow(
            title = stringResource(R.string.glass_effect),
            checked = settings.glassEnabled
        ) { settings.setGlass(it) }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(settings.glassEnabled, RoundedCornerShape(24.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                stringResource(R.string.glass_transparency, (settings.glassAlpha * 100).toInt()),
                style = MaterialTheme.typography.titleMedium
            )
            Slider(
                value = settings.glassAlpha,
                onValueChange = { settings.setGlassAlpha(it) },
                valueRange = 0f..1f,
                enabled = settings.glassEnabled
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(settings.glassEnabled, RoundedCornerShape(24.dp))
                .clickable(onClick = {
                    versionTaps++
                    if (versionTaps >= 7 && !settings.devUnlocked) {
                        settings.setDevUnlocked(true)
                        DevLog.add("Панель разработчика открыта")
                        Toast.makeText(
                            context,
                            context.getString(R.string.dev_panel_opened),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                })
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(stringResource(R.string.version), style = MaterialTheme.typography.titleMedium)
            Text(appVersion(context), style = MaterialTheme.typography.bodyMedium)
            if (!settings.devUnlocked) {
                Text(
                    stringResource(R.string.version_hint),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        if (settings.devUnlocked) {
            OutlinedButton(
                onClick = { showDev = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.dev_panel_btn))
            }
        }
    }
}

@Composable
private fun DevPanel(vm: PlayerViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val settings = PlayerHolder.settings
    val tracks by vm.tracks.collectAsState()
    val favIds by FavoritesStore.ids.collectAsState()
    val explicitIds by ExplicitStore.ids.collectAsState()
    val eq by PlayerHolder.eqState.collectAsState()
    val logs by DevLog.entries.collectAsState()

    val runtime = Runtime.getRuntime()
    val usedMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024)
    val maxMb = runtime.maxMemory() / (1024 * 1024)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(stringResource(R.string.dev_title), style = MaterialTheme.typography.headlineMedium)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(settings.glassEnabled, RoundedCornerShape(24.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            InfoLine(stringResource(R.string.dev_device), "${Build.MANUFACTURER} ${Build.MODEL}")
            InfoLine(stringResource(R.string.dev_android), "${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            InfoLine(stringResource(R.string.dev_app_version), appVersion(context))
            InfoLine(stringResource(R.string.dev_tracks_found), tracks.size.toString())
            InfoLine(stringResource(R.string.dev_in_favorites), favIds.size.toString())
            InfoLine(stringResource(R.string.dev_marked_e), explicitIds.size.toString())
            InfoLine(
                stringResource(R.string.dev_eq),
                if (eq == null) stringResource(R.string.dev_eq_unavailable)
                else stringResource(R.string.dev_eq_available)
            )
            InfoLine(stringResource(R.string.dev_memory), "$usedMb / $maxMb МБ")
        }

        Text(stringResource(R.string.dev_log), style = MaterialTheme.typography.titleMedium)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(settings.glassEnabled, RoundedCornerShape(24.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (logs.isEmpty()) {
                Text(stringResource(R.string.dev_log_empty), style = MaterialTheme.typography.bodySmall)
            }
            logs.forEach { line ->
                Text(line, style = MaterialTheme.typography.bodySmall)
            }
        }

        OutlinedButton(
            onClick = { DevLog.clear() },
            modifier = Modifier.fillMaxWidth()
        ) { Text(stringResource(R.string.dev_clear_log)) }

        OutlinedButton(
            onClick = {
                FavoritesStore.clearAll()
                DevLog.add("Избранное очищено")
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text(stringResource(R.string.dev_clear_favorites)) }

        OutlinedButton(
            onClick = {
                settings.reset()
                DevLog.add("Настройки сброшены")
                Toast.makeText(
                    context,
                    context.getString(R.string.settings_reset_done),
                    Toast.LENGTH_SHORT
                ).show()
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text(stringResource(R.string.dev_reset_settings)) }

        Button(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth()
        ) { Text(stringResource(R.string.back_btn)) }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun appVersion(context: Context): String = try {
    context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
} catch (e: Exception) {
    "?"
}

@Composable
private fun SettingRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val glass = PlayerHolder.settings.glassEnabled
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(glass, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

private fun formatTime(ms: Long): String {
    val totalSeconds = ms.coerceAtLeast(0L) / 1000
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}

private fun formatHz(hz: Int): String =
    if (hz >= 1000) "${hz / 1000} kHz" else "$hz Hz"

private fun formatDb(levelMb: Int): String =
    "%.1f dB".format(levelMb / 100f)
