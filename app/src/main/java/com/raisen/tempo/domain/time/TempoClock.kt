package com.raisen.tempo.domain.time

fun interface TempoClock {
    fun nowMillis(): Long
}

object SystemTempoClock : TempoClock {
    override fun nowMillis(): Long = System.currentTimeMillis()
}
