package app.irouse.android

import android.app.Application
import android.content.Context
import androidx.room.Room
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow

class RouseApp : Application() {
    val graph by lazy { RouseGraph(this) }
}

class RouseGraph(context: Context) {
    private val app = context.applicationContext
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val focusShortcut = MutableStateFlow(false)
    internal val updates by lazy { AppUpdates(app, this) }
    internal val postmarks by lazy { Postmarks(app, scope) }
    private val wakeDatabase by lazy {
        Room.databaseBuilder(app.createDeviceProtectedStorageContext(), WakeDatabase::class.java, "wake.db").build()
    }
    val personal by lazy {
        Room.databaseBuilder(app, PersonalDatabase::class.java, "personal.db").build()
    }
    internal val startup by lazy { AlarmStartup(app) }
    internal val lastAlarm by lazy { LastAlarm(app) }
    val clock by lazy { DeviceAlarm(app) }
    val notifications by lazy { Alerts(app, clock) }
    val wake by lazy { WakeEngine(app, wakeDatabase, { personal.dao() }, clock, notifications) }
    val focus by lazy { FocusEngine(app, personal, clock, notifications) }
    val tones by lazy { ToneImporter(app, personal.dao()) }
}
