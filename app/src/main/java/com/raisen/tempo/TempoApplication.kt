package com.raisen.tempo

import android.app.Application
import com.raisen.tempo.di.TempoAppContainer

class TempoApplication : Application() {
    lateinit var container: TempoAppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = TempoAppContainer(this)
    }
}
