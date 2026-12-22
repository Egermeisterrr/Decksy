package dev.egermeister.decksy.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import javax.inject.Inject

@AndroidEntryPoint
class ReminderReceiver : BroadcastReceiver() {
    @Inject lateinit var scheduler: LocalReminderScheduler

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action !in actions) return
        val result = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                withTimeout(RECEIVER_TIMEOUT_MILLIS) {
                    if (intent.action == LocalReminderScheduler.ACTION_DELIVER) {
                        scheduler.receive(intent.getLongExtra(LocalReminderScheduler.OCCURRENCE, -1))
                    } else {
                        scheduler.reconcileSafely()
                    }
                }
            } finally {
                result.finish()
            }
        }
    }

    private companion object {
        const val RECEIVER_TIMEOUT_MILLIS = 9_000L
        val actions =
            setOf(
                LocalReminderScheduler.ACTION_DELIVER,
                LocalReminderScheduler.ACTION_RETRY,
                Intent.ACTION_BOOT_COMPLETED,
                Intent.ACTION_TIME_CHANGED,
                Intent.ACTION_TIMEZONE_CHANGED,
            )
    }
}
