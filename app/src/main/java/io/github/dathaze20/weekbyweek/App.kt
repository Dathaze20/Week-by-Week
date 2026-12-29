package io.github.dathaze20.weekbyweek

import android.app.Application
import androidx.work.Configuration
import io.github.dathaze20.weekbyweek.data.Backup
import io.github.dathaze20.weekbyweek.data.Db
import io.github.dathaze20.weekbyweek.data.Photos
import io.github.dathaze20.weekbyweek.data.Repo
import io.github.dathaze20.weekbyweek.notify.Alarms
import io.github.dathaze20.weekbyweek.widget.DoseWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

open class App : Application(), Configuration.Provider {
    /** Lets WorkManager start itself when first needed, whatever wakes the app. */
    override val workManagerConfiguration: Configuration get() = Configuration.Builder().build()

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val photos by lazy { Photos(this) }
    open val db: Db by lazy { Db.open(this) }
    open val repo by lazy { Repo(db, photos) }
    val backup by lazy { Backup(this, db, photos) }

    override fun onCreate() {
        super.onCreate()
        start()
    }

    /** Any change to the data also updates the alarms and the widget, so neither can fall behind. */
    protected open fun start() {
        Alarms.channels(this)
        Alarms.safetyNet(this)
        scope.launch {
            repo.data.collectLatest { data ->
                Alarms.reschedule(this@App, data, repo.now())
                DoseWidget.updateAll(this@App, data, repo.now())
            }
        }
    }
}
