package io.github.joshuaklassen.fortykcc.ui

import android.util.Log
import androidx.annotation.StringRes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/** A snackbar message, resolved to text by the UI so it follows the current language. */
data class UserMessage(@param:StringRes val textRes: Int, val args: List<Any> = emptyList())

/** App-wide queue of snackbar messages, shown by the single SnackbarHost in the app shell. */
class UserMessageBus {
    private val channel = Channel<UserMessage>(Channel.BUFFERED)
    val messages: Flow<UserMessage> = channel.receiveAsFlow()

    fun post(message: UserMessage) {
        channel.trySend(message)
    }

    fun post(@StringRes textRes: Int, vararg args: Any) = post(UserMessage(textRes, args.toList()))
}

/**
 * Runs a suspending write in [scope]. Failures are logged and reported through [bus]
 * with [errorRes] instead of crashing the app.
 */
fun CoroutineScope.launchReporting(
    bus: UserMessageBus,
    @StringRes errorRes: Int,
    block: suspend CoroutineScope.() -> Unit,
) = launch {
    try {
        block()
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e("FortyKcc", "Operation failed", e)
        bus.post(errorRes)
    }
}
