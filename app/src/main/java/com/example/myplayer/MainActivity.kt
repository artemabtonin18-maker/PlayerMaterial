package com.example.myplayer

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startService(Intent(this, PlaybackService::class.java))
        setContent {
            // rememberSaveable: при повороте экрана анимация не запускается заново
            var introDone by rememberSaveable { mutableStateOf(false) }
            if (introDone) {
                PlayerScreen()
            } else {
                AppIntro(onFinished = { introDone = true })
            }
        }
    }
}
