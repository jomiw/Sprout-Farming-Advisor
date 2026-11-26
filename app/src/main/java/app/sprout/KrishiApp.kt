package app.sprout

import android.app.Application
import app.sprout.core.AppContainer

class SproutApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // Pick up a model that was side-loaded via adb before launch. Cheap when
        // there isn't one; saves a round trip through Settings when there is.
        container.tryLoadModel()
    }
}
