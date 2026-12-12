package dev.eybad.arbitraje

import android.content.Context
import dev.eybad.arbitraje.data.db.ArbitrajeDatabaseHelper
import dev.eybad.arbitraje.data.db.ArbitrajeRepository
import dev.eybad.arbitraje.data.db.BackupManager
import dev.eybad.arbitraje.data.io.ImportCoordinator
import dev.eybad.arbitraje.data.io.SqliteDbRestorer
import dev.eybad.arbitraje.data.prefs.PreferencesRepository
import dev.eybad.arbitraje.ui.state.MainViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext

    val databaseHelper: ArbitrajeDatabaseHelper = ArbitrajeDatabaseHelper(appContext)
    val repository: ArbitrajeRepository = ArbitrajeRepository(databaseHelper)
    val backupManager: BackupManager = BackupManager(appContext, databaseHelper)
    val preferencesRepository: PreferencesRepository = PreferencesRepository(appContext)
    val dbRestorer: SqliteDbRestorer = SqliteDbRestorer(appContext, databaseHelper.dbName)

    val importCoordinator: ImportCoordinator = ImportCoordinator(
        repository = repository,
        backupManager = backupManager,
        dbRestorer = dbRestorer,
        onDatabaseReplaced = {},
    )

    val mainViewModel: MainViewModel = MainViewModel(
        repository = repository,
        backupManager = backupManager,
        preferencesRepository = preferencesRepository,
        importCoordinator = importCoordinator,
    )

    init {
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { backupManager.cleanupOldExportCache() }
        }
    }
}
