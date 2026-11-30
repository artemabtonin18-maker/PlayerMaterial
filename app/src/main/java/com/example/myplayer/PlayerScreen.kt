package com.example.myplayer

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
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
                        label = { Text("Треки") }
                    )
                    NavigationBarItem(
                        selected = tab == 1,
                        onClick = { tab = 1 },
                        icon = { Text("EQ") },
                        label = { Text("Эквалайзер") }
                    )
                    NavigationBarItem(
                        selected = tab == 2,
                        onClick = { tab = 2 },
                        icon = { Text("⚙") },
                        label = { Text("Настройки") }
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
            when (tab) {
                0 -> LibraryTab(vm, granted)
                1 -> EqualizerTab()
                else -> SettingsTab()
            }
        }
    }

    if (showFull) {
        FullPlayerSheet(vm = vm, onDismiss = { showFull = false })
    }
}

@Composable
private fun LibraryTab(vm: PlayerViewModel, granted: Boolean) {
    val tracks by vm.tracks.collectAsState()
    val currentIndex by vm.currentIndex.collectAsState()

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("Музыка", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(12.dp))

        if (!granted) {
            Text("Нужен доступ к музыке. Дай разрешение в настройках приложения.")
        } else if (tracks.isEmpty()) {
            Text("Треки не найдены. Добавь музыку на телефон и перезапусти приложение.")
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(tracks) { index, track ->
                TrackRow(
                    track = track,
                    selected = index == currentIndex,
                    onClick = { vm.playAt(index) }
                )
            }
        }
    }
}

@Composable
private fun TrackRow(track: Track, selected: Boolean, onClick: () -> Unit) {
    val glass = PlayerHolder.settings.glassEnabled
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(glass, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(16.dp)
    ) {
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
}

@Composable
private fun MiniPlayer(vm: PlayerViewModel, onOpen: () -> Unit) {
    val tracks by vm.tracks.collectAsState()
    val currentIndex by vm.currentIndex.collectAsState()
    val isPlaying by vm.isPlaying.collectAsState()
    val track = tracks.getOrNull(currentIndex) ?: return
    val glass = PlayerHolder.settings.glassEnabled

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .liquidGlass(glass, RoundedCornerShape(20.dp))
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
            Text(if (isPlaying) "Пауза" else "Играть")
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
    val favIds by FavoritesStore.ids.collectAsState()
    val sleepEnd by PlayerHolder.sleepEnd.collectAsState()
    val track = tracks.getOrNull(currentIndex)
    val glass = PlayerHolder.settings.glassEnabled
    val liked = track != null && favIds.contains(track.id.toString())

    var duration by remember { mutableLongStateOf(0L) }
    var dragging by remember { mutableStateOf(false) }
    var sliderValue by remember { mutableFloatStateOf(0f) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }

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
    val sleepText = sleepEnd?.let {
        "Остановится через ${((it - now) / 60_000L).coerceAtLeast(0L) + 1} мин"
    } ?: "Таймер сна выключен"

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
            text = track?.title ?: "Ничего не играет",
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
            Button(onClick = { vm.previous() }) { Text("Назад") }
            Button(onClick = { vm.togglePlayPause() }) {
                Text(if (isPlaying) "Пауза" else "Играть")
            }
            Button(onClick = { vm.next() }) { Text("Вперёд") }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { vm.toggleRepeat() }) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_repeat),
                    contentDescription = "Зациклить трек",
                    tint = if (repeatOne) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = { vm.toggleShuffle() }) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_shuffle),
                    contentDescription = "Перемешать",
                    tint = if (shuffle) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                enabled = track != null,
                onClick = { track?.let { FavoritesStore.toggle(it.id) } }
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_heart),
                    contentDescription = "Лайк",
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
                    contentDescription = "Поделиться",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        Text(sleepText, style = MaterialTheme.typography.bodyMedium)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            OutlinedButton(onClick = { PlayerHolder.startSleepTimer(15) }) { Text("15 мин") }
            OutlinedButton(onClick = { PlayerHolder.startSleepTimer(30) }) { Text("30 мин") }
            OutlinedButton(onClick = { PlayerHolder.startSleepTimer(60) }) { Text("60 мин") }
            OutlinedButton(onClick = { PlayerHolder.cancelSleepTimer() }) { Text("Выкл") }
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
    context.startActivity(Intent.createChooser(intent, "Поделиться треком"))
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
        Text("Эквалайзер", style = MaterialTheme.typography.headlineMedium)

        val eq = info
        if (eq == null) {
            Text("Эквалайзер станет доступен, когда начнёт играть трек. Запусти любой трек из списка.")
        } else {
            EqualizerControls(eq)
        }
    }
}

@Composable
private fun EqualizerControls(eq: EqInfo) {
    val glass = PlayerHolder.settings.glassEnabled

    SettingRow(title = "Эквалайзер включён", checked = eq.enabled) {
        PlayerHolder.setEnabled(it)
    }

    Text("Пресеты", style = MaterialTheme.typography.titleMedium)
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
private fun SettingsTab() {
    val settings = PlayerHolder.settings

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Настройки", style = MaterialTheme.typography.headlineMedium)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(settings.glassEnabled, RoundedCornerShape(24.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Тема", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0 to "Системная", 1 to "Светлая", 2 to "Тёмная").forEach { (mode, label) ->
                    FilterChip(
                        selected = settings.themeMode == mode,
                        onClick = { settings.setThemeMode(mode) },
                        label = { Text(label) }
                    )
                }
            }
        }

        SettingRow(
            title = "Цвета Material You (Android 12+)",
            checked = settings.dynamicColor
        ) { settings.setDynamicColor(it) }

        SettingRow(
            title = "Эффект стекла",
            checked = settings.glassEnabled
        ) { settings.setGlass(it) }
    }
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
