package com.example

import android.app.Application
import com.example.data.AppDatabase
import com.example.data.TutorRepository

class TutorApplication : Application() {
    companion object {
        lateinit var instance: TutorApplication
            private set
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        com.example.data.api.NetworkMonitor.initialize(this)
    }

    val database by lazy { AppDatabase.getDatabase(this) }
    val repository by lazy { TutorRepository(database.tutorDao()) }
}
