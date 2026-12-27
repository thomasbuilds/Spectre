package dev.thomasbuilds.spectre.core

import android.Manifest
import android.content.Context
import android.location.LocationManager
import android.util.Log
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.flowWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.runningReduce
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val TAG = "Source"
private val STATUS_POLL_INTERVAL = 5.seconds
private val GRANT_POLL_INTERVAL = 500.milliseconds

// Android refuses a sixth Bluetooth scan start within 30 seconds, so retries can't come any faster.
private val SESSION_RETRY_DELAY = 6.seconds

private val LOCATION_PERMISSIONS = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

enum class SourceStatus { OK, LOCATION_OFF, NO_PERMISSION, UNSUPPORTED, RADIO_OFF, NO_SIM, FAILED }

interface Signal {
  val key: String
  val isStale: Boolean get() = false
}

data class SourceState<out T : Signal>(
  val status: SourceStatus = SourceStatus.OK,
  val ready: Boolean = false,
  val signals: List<T> = emptyList(),
  val modemLabel: String? = null,
  val isThrottled: Boolean = false
)

enum class Source(val title: String, val permissions: List<String>) {
  CELLULAR("Cellular", listOf(Manifest.permission.READ_PHONE_STATE) + LOCATION_PERMISSIONS),
  WIFI("Wi-Fi", LOCATION_PERMISSIONS),
  BLUETOOTH("Bluetooth", LOCATION_PERMISSIONS + Manifest.permission.BLUETOOTH_SCAN + Manifest.permission.BLUETOOTH_CONNECT),
  GNSS("GNSS", LOCATION_PERMISSIONS)
}

/** The status of a source, checked every few seconds and on every broadcast of [actions]. */
internal fun Context.statusFlow(permissions: List<String>, vararg actions: String, radioStatus: () -> SourceStatus): Flow<SourceStatus> =
  merge(ticker(STATUS_POLL_INTERVAL), nowAndOnBroadcast(LocationManager.MODE_CHANGED_ACTION, *actions), grants(permissions))
    .map {
      when {
        !isLocationEnabled -> SourceStatus.LOCATION_OFF
        !hasPermissions(permissions) -> SourceStatus.NO_PERMISSION
        else -> radioStatus.orOk()
      }
    }.distinctUntilChanged()

/** A status that can't be read counts as OK, because the session fails as well if the radio really doesn't work. */
private fun (() -> SourceStatus).orOk(): SourceStatus = try {
  this()
} catch (e: RuntimeException) {
  Log.w(TAG, "Status check failed", e)
  SourceStatus.OK
}

/** Emits once the permissions are granted. Android doesn't announce it, so this polls while the app is in the foreground. */
private fun Context.grants(permissions: List<String>): Flow<Unit> = flow {
  while (!hasPermissions(permissions)) delay(GRANT_POLL_INTERVAL)
  emit(Unit)
}.flowWithLifecycle(ProcessLifecycleOwner.get().lifecycle, Lifecycle.State.RESUMED)

/**
 * Runs a [session] while the status is OK. The status checks and the sessions of a source share one thread at a time,
 * so a session that takes its callbacks through [callbackExecutor] needs no locks.
 *
 * An empty state comes first, so that a slow status check doesn't hold back the other sources.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun <T : Signal> Flow<SourceStatus>.whileOk(
  source: Source,
  warmup: Duration,
  session: () -> Flow<SourceState<T>>
): Flow<SourceState<T>> = flatMapLatest { status ->
  if (status == SourceStatus.OK) {
    session().readyAfter(warmup).restarting(source)
  } else {
    flowOf(SourceState(status = status, ready = true))
  }
}.conflate().flowOn(Dispatchers.IO.limitedParallelism(1)).onStart { emit(SourceState()) }

/** A source is ready from its first data on, or once the warm-up is over. After that, an empty result means that nothing is there. */
private fun <T : Signal> Flow<SourceState<T>>.readyAfter(warmup: Duration): Flow<SourceState<T>> {
  val warmedUp = flow {
    emit(false)
    delay(warmup)
    emit(true)
  }

  return onStart { emit(SourceState()) }
    .combine(warmedUp) { state, isWarm -> state.copy(ready = state.ready || isWarm || state.signals.any { !it.isStale }) }
    .runningReduce { previous, latest -> latest.copy(ready = previous.ready || latest.ready) }
}

/**
 * Restarts a session that fails. Its last state stays until the new session is ready, so a brief error goes unnoticed,
 * and the source reads FAILED from the second failure in a row.
 */
private fun <T : Signal> Flow<SourceState<T>>.restarting(source: Source): Flow<SourceState<T>> = flow {
  var failures = 0

  emitAll(
    this@restarting
      .onEach { if (it.ready) failures = 0 }
      .filter { it.ready || failures == 0 }
      .retryWhen { cause, _ ->
        if (cause !is Exception) return@retryWhen false
        Log.w(TAG, "${source.title} session failed, restarting", cause)
        if (++failures > 1) emit(SourceState(status = SourceStatus.FAILED, ready = true))
        delay(SESSION_RETRY_DELAY)
        true
      }
  )
}
