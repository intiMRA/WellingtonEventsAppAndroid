package nz.wellingtonevents.app

import android.app.Application

class WellingtonEventsApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
