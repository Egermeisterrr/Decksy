package dev.egermeister.decksy.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@AndroidEntryPoint
class ReminderReceiver : BroadcastReceiver() {
    @Inject internal lateinit var scheduler: LocalReminderScheduler

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in actions) return
        val result = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runReminderWork(RECEIVER_TIMEOUT, scheduler::recover, result::finish) {
                if (intent.action == LocalReminderScheduler.ACTION_DELIVER) {
                    scheduler.receive(intent.getLongExtra(LocalReminderScheduler.OCCURRENCE, -1))
                } else {
                    scheduler.reconcile()
                }
            }
        }
    }

    private companion object {
        val RECEIVER_TIMEOUT = 9.seconds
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
