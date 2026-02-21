package com.example.healthassessment

import android.app.Application
import android.content.Context

class MyApplication : Application() {

    companion object {
        lateinit var instance: MyApplication
            private set

        fun getAppContext(): Context {
            return instance.applicationContext
        }
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
    }
}