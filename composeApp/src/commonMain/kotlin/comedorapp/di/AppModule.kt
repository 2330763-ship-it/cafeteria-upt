package comedorapp.di

import comedorapp.data.local.database.ComedorDatabase
import comedorapp.data.local.database.buildComedorDatabase
import comedorapp.data.preferences.DataStoreTokenStore
import comedorapp.data.preferences.UserPreferences
import comedorapp.data.preferences.createDataStore
import comedorapp.data.remote.ApiService
import comedorapp.data.repository.ComedorRepository
import comedorapp.platform.TokenStore
import comedorapp.platform.createPlatformHttpClient
import comedorapp.push.createPushManager
import comedorapp.sensors.createLocationProvider
import comedorapp.sensors.createQrScanner
import comedorapp.ui.ComedorViewModel
import org.koin.core.context.startKoin
import org.koin.dsl.module

/**
 * Inyección de dependencias con Koin.
 *
 * [baseUrl] se inyecta por build: en Android viene de `BuildConfig.API_BASE_URL`
 * (debug -> emulador local, release -> Railway).
 */
fun appModule(baseUrl: String) = module {
    single { buildComedorDatabase() }
    single { get<ComedorDatabase>().usuarioDao() }
    single { get<ComedorDatabase>().productoDao() }
    single { get<ComedorDatabase>().pedidoDao() }
    single { createDataStore() }
    single { UserPreferences(get()) }
    single<TokenStore> { DataStoreTokenStore(get()) }
    single { createPlatformHttpClient() }
    single { ApiService(baseUrl = baseUrl, tokenStore = get(), client = get()) }
    single { createPushManager() }
    single { createQrScanner() }
    single { createLocationProvider() }
    single {
        ComedorRepository(
            api = get(),
            tokenStore = get(),
            usuarioDao = get(),
            productoDao = get(),
            pedidoDao = get(),
            prefs = get(),
        )
    }
    single {
        ComedorViewModel(
            repository = get(),
            prefs = get(),
            pushManager = get(),
            qrScanner = get(),
            locationProvider = get(),
        )
    }
}

/** Arranca Koin una sola vez desde el punto de entrada de cada plataforma. */
fun initKoin(baseUrl: String) {
    startKoin {
        modules(appModule(baseUrl))
    }
}
