package mx.edu.upt.comedorapp

import android.app.Application
import comedorapp.di.initKoin
import comedorapp.platform.AndroidContextHolder

class ComedorApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AndroidContextHolder.init(this)
        NotificacionesPedidos.crearCanal(this)
        initKoin(BuildConfig.API_BASE_URL)
    }
}
