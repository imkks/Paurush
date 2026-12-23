package com.imkks.menshealth

import android.app.Application
import com.imkks.menshealth.data.AppRepository

class MensHealthApp : Application() {
    lateinit var repository: AppRepository
        private set

    override fun onCreate() {
        super.onCreate()
        repository = AppRepository(this)
    }
}
