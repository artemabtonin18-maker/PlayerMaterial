package com.example.myplayer

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun PlayerScreen(vm: PlayerViewModel = viewModel()) {
    val context = LocalContext.current
    val tracks by vm.tracks.collectAsState()
    val currentIndex by vm.currentIndex.collectAsState()
    val isPlaying by vm.isPlaying.collectAsState()

    val permission = if (Build.VERSION.SDK_INT >= 33) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { result ->
        granted = result
    }

    LaunchedEffect(Unit) {
        if (!granted) permissionLauncher.launch(permission)
    }

    LaunchedEffect(granted) {
        if (granted) vm.loadTracks()
    }

    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding).fillMaxSize()) {

            if (!granted) {
                Text(
                    text = "Нужно разрешение на доступ к музыке, чтобы показать треки.",
                    modifier = Modifier.padding(16.dp)
                )
                Button(
                    onClick = { permissionLauncher.launch(permission) },
                    modifier = Modifier.padding(horizontal = 16.dp)
                ) {
                    Text("Дать разрешение")
                }
            }

            if (tracks.isEmpty() && granted) {
                Text(
                    text = "Треки не найдены. Добавь музыку на телефон и перезапусти приложение.",
                    modifier = Modifier.padding(16.dp)
                )
            }

            LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                itemsIndexed(tracks) { index, track ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { vm.playAt(index) }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = track.title,
                            style = androidx.compose.material3.MaterialTheme.typography.bodyLarge
                        )
                        Text(
                            text = track.artist,
                            style = androidx.compose.material3.MaterialTheme.typography.bodySmall
                        )
                    }
                    HorizontalDivider()
                }
            }

            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                val nowPlaying = tracks.getOrNull(currentIndex)
                Text(
                    text = nowPlaying?.let { "${it.title} — ${it.artist}" } ?: "Ничего не играет"
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(onClick = { vm.previous() }) { Text("Назад") }
                    Button(onClick = { vm.togglePlayPause() }) {
                        Text(if (isPlaying) "Пауза" else "Играть")
                    }
                    Button(onClick = { vm.next() }) { Text("Вперёд") }
                }
            }
        }
    }
}
