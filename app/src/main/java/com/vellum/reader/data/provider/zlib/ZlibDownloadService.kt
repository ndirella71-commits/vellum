package com.vellum.reader.data.provider.zlib

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import com.vellum.reader.MainActivity
import com.vellum.reader.R
import com.vellum.reader.VellumApplication
import com.vellum.reader.di.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground download for Z-Library books. Uses a quiet, low-importance notification with
 * progress (no modal, no sound); failures keep a Retry action on the notification.
 */
class ZlibDownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var container: AppContainer

    override fun onCreate() {
        super.onCreate()
        container = (application as VellumApplication).container
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val bookId = intent?.getStringExtra(EXTRA_BOOK_ID).orEmpty()
        if (bookId.isBlank()) {
            stopSelf()
            return START_NOT_STICKY
        }
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            progressNotification("Preparing download…", 0, indeterminate = true),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            },
        )
        scope.launch {
            val book = container.libraryRepository.getBook(bookId)
            if (book == null) {
                finishFailure(bookId, "Book not found.", needsLogin = false, retryable = false)
                return@launch
            }
            val result = container.zlibDownloadManager.download(book) { progress ->
                container.zlibDownloadCoordinator.update(
                    ZlibDownloadStatus(bookId = bookId, running = true, progress = progress),
                )
                notify(progressNotification(book.title, (progress * 100).toInt().coerceIn(0, 100), indeterminate = false))
            }
            when (result) {
                is DownloadResult.Success -> {
                    container.zlibDownloadCoordinator.update(
                        ZlibDownloadStatus(bookId = bookId, success = true, progress = 1f),
                    )
                    notify(doneNotification(book.title))
                    ServiceCompat.stopForeground(this@ZlibDownloadService, ServiceCompat.STOP_FOREGROUND_DETACH)
                    stopSelf()
                }
                is DownloadResult.Failure -> finishFailure(
                    bookId = bookId,
                    message = result.message,
                    needsLogin = result.needsLogin,
                    retryable = result.retryable,
                )
            }
        }
        return START_NOT_STICKY
    }

    private fun finishFailure(bookId: String, message: String, needsLogin: Boolean, retryable: Boolean) {
        container.zlibDownloadCoordinator.update(
            ZlibDownloadStatus(
                bookId = bookId,
                error = message,
                needsLogin = needsLogin,
                retryable = retryable,
            ),
        )
        notify(failureNotification(bookId, message, retryable))
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun notify(notification: android.app.Notification) {
        runCatching { NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, notification) }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Downloads",
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = "Quiet download progress for Z-Library books."
                    setSound(null, null)
                    enableVibration(false)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    private fun baseBuilder(title: String): NotificationCompat.Builder =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setColor(0xFFD9B36C.toInt())
            .setContentTitle(title)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent())

    private fun progressNotification(title: String, percent: Int, indeterminate: Boolean): android.app.Notification =
        baseBuilder("Downloading $title")
            .setContentText(if (indeterminate) "Starting…" else "$percent%")
            .setProgress(100, percent, indeterminate)
            .setOngoing(true)
            .build()

    private fun doneNotification(title: String): android.app.Notification =
        baseBuilder("Downloaded · $title")
            .setContentText("Ready to read in Vellum.")
            .setAutoCancel(true)
            .setOngoing(false)
            .build()

    private fun failureNotification(bookId: String, message: String, retryable: Boolean): android.app.Notification {
        val builder = baseBuilder("Download failed")
            .setContentText(message)
            .setAutoCancel(true)
            .setOngoing(false)
        if (retryable) {
            val retryIntent = Intent(this, ZlibDownloadService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_BOOK_ID, bookId)
            }
            val pending = PendingIntent.getService(
                this,
                bookId.hashCode(),
                retryIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(0, "Retry", pending)
        }
        return builder.build()
    }

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val ACTION_START = "com.vellum.reader.action.ZLIB_DOWNLOAD"
        const val EXTRA_BOOK_ID = "book_id"
        const val CHANNEL_ID = "vellum_downloads"
        private const val NOTIFICATION_ID = 4301
    }
}
