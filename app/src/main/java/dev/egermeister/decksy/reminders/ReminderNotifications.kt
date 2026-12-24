package dev.egermeister.decksy.reminders

internal fun interface ReminderNotifications {
    fun post(message: String)
}
