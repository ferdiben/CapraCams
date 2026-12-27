package it.capracotta.cams

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class TimelapseBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        when (action) {
            Intent.ACTION_SHUTDOWN -> {
                // Segna eventuali sessioni attive come da recuperare
                TimelapseStorage.listPendingSessions(context).forEach { (_, meta) ->
                    if (meta.status != TimelapseSessionMeta.STATUS_CANCELLED) {
                        TimelapseStorage.saveSessionMeta(
                            context,
                            meta.copy(
                                status = TimelapseSessionMeta.STATUS_NEEDS_RECOVERY,
                                lastUpdatedAt = System.currentTimeMillis(),
                            ),
                        )
                    }
                }
            }

            Intent.ACTION_BOOT_COMPLETED -> {
                // Su Android 15 non si può avviare un FGS dataSync da BOOT_COMPLETED: usiamo WorkManager
                TimelapseRecoveryWorker.enqueueIfNeeded(context.applicationContext)
            }
        }
    }
}
