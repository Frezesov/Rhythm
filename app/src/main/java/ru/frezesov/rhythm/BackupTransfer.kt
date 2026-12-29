package ru.frezesov.rhythm

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import java.io.File
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class RecoveryFile(file: File) {
    private val source = AtomicFile(file)

    fun save(backup: Backup) {
        val bytes = BackupFile.encode(backup)
        val out = source.startWrite()
        try {
            out.write(bytes)
            source.finishWrite(out)
        } catch (e: Exception) {
            source.failWrite(out)
            throw e
        }
        check(read() == backup)
    }

    fun read() = source.openRead().use { BackupFile.read(it) }
    fun exists() = source.baseFile.exists()
    fun delete() {
        source.delete()
        check(!exists())
    }
}

enum class TransferStatus { SAVED, UNVERIFIED, RESTORED, REMOVED, INVALID, VERSION, SIZE, READ_ERROR, WRITE_ERROR, RESTORE_ERROR }

class BackupTransfer(
    private val app: Context,
    private val storage: Storage,
    private val scope: CoroutineScope,
    private val restored: (Ledger) -> Unit
) {
    private val prefs = app.getSharedPreferences("preferences", Context.MODE_PRIVATE)
    private val recovery = RecoveryFile(File(app.noBackupFilesDir, "before-restore.json"))
    var hasRecovery by mutableStateOf(false)
        private set
    var lastExport by mutableLongStateOf(prefs.getLong("last_backup", 0))
        private set
    var busy by mutableStateOf(false)
        private set
    var preview by mutableStateOf<Backup?>(null)
        private set
    var status by mutableStateOf<TransferStatus?>(null)
        private set

    init {
        scope.launch { hasRecovery = withContext(Dispatchers.IO) { recovery.exists() } }
    }

    fun dismiss() {
        if (!busy) {
            status = null
            preview = null
        }
    }

    private fun <T> run(failure: TransferStatus, io: () -> T, done: (T) -> Unit) {
        if (busy) return
        busy = true
        status = null
        scope.launch {
            try {
                done(withContext(Dispatchers.IO) { io() })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status = when (e) {
                    is BackupFile.UnsupportedVersion -> TransferStatus.VERSION
                    is BackupFile.TooLarge -> TransferStatus.SIZE
                    is IllegalArgumentException, is IllegalStateException, is java.time.DateTimeException,
                    is java.io.EOFException, is android.util.MalformedJsonException ->
                        if (failure == TransferStatus.READ_ERROR) TransferStatus.INVALID else failure
                    else -> failure
                }
            } finally {
                hasRecovery = withContext(Dispatchers.IO) { recovery.exists() }
                busy = false
            }
        }
    }

    private fun read(uri: Uri): Backup {
        require(uri.scheme == ContentResolver.SCHEME_CONTENT)
        return checkNotNull(app.contentResolver.openInputStream(uri)).use { BackupFile.read(it) }
    }

    fun export(uri: Uri) = run(TransferStatus.WRITE_ERROR, {
        require(uri.scheme == ContentResolver.SCHEME_CONTENT)
        val backup = storage.snapshot()
        val bytes = BackupFile.encode(backup)
        checkNotNull(app.contentResolver.openOutputStream(uri, "wt")).use { it.write(bytes) }
        // Некоторые поставщики документов разрешают запись, но не чтение созданного файла.
        val checked = try { read(uri) } catch (_: SecurityException) { null } catch (_: java.io.FileNotFoundException) { null }
        if (checked != null) check(checked == backup)
        checked != null
    }) { verified ->
        if (verified) {
            lastExport = Instant.now().toEpochMilli()
            prefs.edit { putLong("last_backup", lastExport) }
            status = TransferStatus.SAVED
        } else status = TransferStatus.UNVERIFIED
    }

    fun inspect(uri: Uri) = run(TransferStatus.READ_ERROR, { read(uri) }) { preview = it }
    fun inspectRecovery() = run(TransferStatus.READ_ERROR, { recovery.read() }) { preview = it }
    fun removeRecovery() = run(TransferStatus.WRITE_ERROR, { recovery.delete() }) { status = TransferStatus.REMOVED }

    fun restore() {
        val source = preview ?: return
        preview = null
        run(TransferStatus.RESTORE_ERROR, {
            // От уведомления по старой базе не должна остаться отметка в новой базе с тем же id.
            synchronized(Reminders) {
                val previous = storage.snapshot()
                recovery.save(previous)
                storage.restore(source)
                Reminders.afterRestore(app)
            }
        }) {
            restored(source.ledger)
            status = TransferStatus.RESTORED
        }
    }
}
