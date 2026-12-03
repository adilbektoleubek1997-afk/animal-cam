package com.animalcam.finder

import android.app.Application
import com.animalcam.finder.scan.Scanner

class AnimalCamApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Scanner.createChannel(this)
    }
}
