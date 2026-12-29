package com.alqercity.wirelessreceive

import android.content.Context
import com.alqercity.wirelessreceive.data.AndroidUploadStorage
import com.alqercity.wirelessreceive.data.AppDatabase
import com.alqercity.wirelessreceive.data.AppPreferences
import com.alqercity.wirelessreceive.data.PreferencesRepository
import com.alqercity.wirelessreceive.security.PinAuthManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn

class AppContainer(context: Context) {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: AppDatabase = AppDatabase.getInstance(context)
    val preferencesRepository: PreferencesRepository = PreferencesRepository(context)
    val pinAuthManager: PinAuthManager = PinAuthManager()

    private val prefsState = preferencesRepository.preferencesFlow.stateIn(
        scope = appScope,
        started = SharingStarted.Eagerly,
        initialValue = AppPreferences()
    )

    val currentPreferences: AppPreferences
        get() = prefsState.value

    val uploadStorage: AndroidUploadStorage = AndroidUploadStorage(
        context = context.applicationContext,
        preferencesProvider = { currentPreferences }
    )
}
