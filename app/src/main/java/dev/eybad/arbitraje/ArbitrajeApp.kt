package dev.eybad.arbitraje

import android.app.Application

class ArbitrajeApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
