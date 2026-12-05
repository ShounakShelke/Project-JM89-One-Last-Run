package com.stridepulse.tracker

import android.app.Application
import android.content.Context
import org.osmdroid.config.Configuration
import java.io.File

class StridePulseApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val osmConfig = Configuration.getInstance()
        val prefs = getSharedPreferences("${packageName}_preferences", Context.MODE_PRIVATE)
        osmConfig.load(this, prefs)
        osmConfig.userAgentValue = "JM89-OneLastRun/1.0.1 (OfflineRunner)"
        val basePath = File(cacheDir, "osmdroid")
        osmConfig.osmdroidBasePath = basePath
        osmConfig.osmdroidTileCache = File(basePath, "tiles")
    }
}
