package town.pablo.horaires_transports

import android.app.Application
import town.pablo.horaires_transports.di.AppContainer

class HorairesApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

/** Convenience accessor from any Context. */
val android.content.Context.appContainer: AppContainer
    get() = (applicationContext as HorairesApp).container
