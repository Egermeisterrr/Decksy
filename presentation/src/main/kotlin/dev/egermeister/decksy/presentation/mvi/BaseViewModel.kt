package dev.egermeister.decksy.presentation.mvi

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow

internal abstract class BaseViewModel<S, I, E>(
    initial: S,
) : ViewModel() {
    protected val mutableState = MutableStateFlow(initial)
    val state = mutableState.asStateFlow()
    protected val effectChannel = Channel<E>(Channel.BUFFERED)
    val effects = effectChannel.receiveAsFlow()

    abstract fun onIntent(intent: I)
}
