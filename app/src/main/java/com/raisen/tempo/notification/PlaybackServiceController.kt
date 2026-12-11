package com.raisen.tempo.notification

interface PlaybackServiceController {
    fun ensureRunning()

    fun stopIfRunning()

    companion object {
        val NoOp: PlaybackServiceController = object : PlaybackServiceController {
            override fun ensureRunning() = Unit
            override fun stopIfRunning() = Unit
        }
    }
}
