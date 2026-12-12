package comedorapp.di

import comedorapp.data.remote.ApiService
import comedorapp.data.repository.ComedorRepository
import comedorapp.platform.createPlatformHttpClient
import comedorapp.platform.createTokenStore
import comedorapp.ui.ComedorViewModel
import org.koin.core.context.startKoin
import org.koin.dsl.module

/**
 * Inyección de dependencias con Koin.
 *
 * [baseUrl] se inyecta por build: en Android viene de `BuildConfig.API_BASE_URL`
 * (debug → emulador local, release → Railway).
 */
fun appModule(baseUrl: String) = module {
    single { createTokenStore() }
    single { createPlatformHttpClient() }
    single { ApiService(baseUrl = baseUrl, tokenStore = get(), client = get()) }
    single { ComedorRepository(api = get(), tokenStore = get()) }
    single { ComedorViewModel(repository = get()) }
}

/** Arranca Koin una sola vez desde el punto de entrada de cada plataforma. */
fun initKoin(baseUrl: String) {
    startKoin {
        modules(appModule(baseUrl))
    }
}
