package com.example.myplayer

import android.app.Application

class PlayerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        PlayerHolder.init(this)
    }
}
