package com.ys.weather

import android.app.Application
import com.ys.weather.worker.WeatherSyncWorker

class WeatherApp : Application() {
    override fun onCreate() {
        super.onCreate()
        WeatherSyncWorker.schedule(this)
    }
}
