package com.example

import android.app.Application
import com.example.data.local.IptvDatabase
import com.example.data.local.SettingsDataStore
import com.example.data.repository.IptvRepository
import com.example.player.PlayerController
import com.example.security.CredentialCipher

class IptvApplication : Application() {

    lateinit var database: IptvDatabase
        private set

    lateinit var settingsDataStore: SettingsDataStore
        private set

    lateinit var repository: IptvRepository
        private set

    lateinit var playerController: PlayerController
        private set

    override fun onCreate() {
        super.onCreate()
        database = IptvDatabase.getInstance(this)
        settingsDataStore = SettingsDataStore(this)
        repository = IptvRepository(
            context = this,
            db = database,
            settingsStore = settingsDataStore,
            cipher = CredentialCipher(this)
        )
        playerController = PlayerController(this)
    }
}
