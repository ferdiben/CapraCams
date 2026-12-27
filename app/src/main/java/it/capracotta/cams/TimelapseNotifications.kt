package it.capracotta.cams

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.util.Locale

object TimelapseNotifications {
    const val CHANNEL_PROGRESS = "timelapse_progress"
    const val CHANNEL_DONE = "timelapse_done"
    const val NOTIFICATION_ID_PROGRESS = 1001
    private const val NOTIFICATION_ID_DONE_BASE = 1002

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val progressChannel = NotificationChannel(
            CHANNEL_PROGRESS,
            "Timelapse in corso",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Avanzamento cattura e creazione timelapse"
        }

        val doneChannel = NotificationChannel(
            CHANNEL_DONE,
            "Timelapse completati",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Notifica quando un timelapse è pronto"
        }

        manager.createNotificationChannel(progressChannel)
        manager.createNotificationChannel(doneChannel)
    }

    fun canPost(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    fun buildProgressNotification(context: Context, progress: TimelapseProgress): Notification {
        ensureChannels(context)

        val openAppIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(TimelapseService.EXTRA_OPEN_TAB, TimelapseService.TAB_TIMELAPSE)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val cancelIntent = PendingIntent.getService(
            context,
            1,
            Intent(context, TimelapseService::class.java).apply {
                action = TimelapseService.ACTION_CANCEL
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_PROGRESS)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle("Timelapse · ${progress.webcamName}")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)
            .addAction(0, "Annulla", cancelIntent)

        if (progress.phase == TimelapsePhase.CAPTURING) {
            val remainingMin =
                ((progress.endsAt - System.currentTimeMillis()).coerceAtLeast(0L) / 60_000L) + 1
            builder
                .setContentText(
                    "Scatti: ${progress.capturedFrames}/${progress.expectedFrames} · ~$remainingMin min"
                )
                .setProgress(progress.expectedFrames.coerceAtLeast(1), progress.capturedFrames, false)

            if (progress.capturedFrames >= 2) {
                val finishNowIntent = PendingIntent.getService(
                    context,
                    2,
                    Intent(context, TimelapseService::class.java).apply {
                        action = TimelapseService.ACTION_FINISH_NOW
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                builder.addAction(0, "Genera ora", finishNowIntent)
            }
        } else {
            builder
                .setContentText("Creazione video MP4 (${progress.encodingPercent}%)...")
                .setProgress(100, progress.encodingPercent, progress.encodingPercent == 0)
        }

        return builder.build()
    }

    fun notifyProgress(context: Context, progress: TimelapseProgress) {
        if (!canPost(context)) return
        try {
            NotificationManagerCompat.from(context)
                .notify(NOTIFICATION_ID_PROGRESS, buildProgressNotification(context, progress))
        } catch (_: SecurityException) {
            // Permesso notifiche revocato dall'utente
        }
    }

    fun sendCompletionNotification(
        context: Context,
        record: TimelapseRecord,
        wasRecovered: Boolean = false,
    ) {
        if (!canPost(context)) return
        ensureChannels(context)

        val openIntent = PendingIntent.getActivity(
            context,
            record.id.hashCode(),
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(TimelapseService.EXTRA_OPEN_TAB, TimelapseService.TAB_TIMELAPSE)
                putExtra(TimelapseService.EXTRA_RECORD_ID, record.id)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val durationLabel = String.format(Locale.ITALY, "%.1fs", record.videoDurationSec)
        val title = if (wasRecovered) {
            "Timelapse salvato fino al punto raggiunto"
        } else {
            "Timelapse pronto!"
        }
        val body = if (wasRecovered) {
            "Dopo l'interruzione, il timelapse di ${record.webcamName} è stato salvato con ${record.frameCount} scatti ($durationLabel) in Galleria."
        } else {
            "Il timelapse di ${record.webcamName} (${record.frameCount} scatti, $durationLabel) è stato creato e salvato in Galleria."
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_DONE)
            .setSmallIcon(android.R.drawable.ic_menu_slideshow)
            .setContentTitle(title)
            .setContentText("${record.webcamName} · ${record.frameCount} scatti ($durationLabel)")
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()

        try {
            NotificationManagerCompat.from(context)
                .notify(NOTIFICATION_ID_DONE_BASE + (record.id.hashCode() and 0x0FFF), notification)
        } catch (_: SecurityException) {
            // Permesso notifiche revocato dall'utente
        }
    }

    fun sendInterruptedTooShortNotification(
        context: Context,
        webcamName: String,
        frameCount: Int,
    ) {
        if (!canPost(context)) return
        ensureChannels(context)

        val openIntent = PendingIntent.getActivity(
            context,
            99,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(TimelapseService.EXTRA_OPEN_TAB, TimelapseService.TAB_TIMELAPSE)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_DONE)
            .setSmallIcon(android.R.drawable.ic_menu_report_image)
            .setContentTitle("Timelapse interrotto · $webcamName")
            .setContentText("Raccolti solo $frameCount scatti prima dello spegnimento (minimo 2).")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_DONE_BASE + 99, notification)
        } catch (_: SecurityException) {
            // Permesso notifiche revocato dall'utente
        }
    }
}
