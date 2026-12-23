package dev.thomasbuilds.spectre.core

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import java.util.concurrent.Executor

/** Long enough for a rotation, so that a flow doesn't stop and start again with the activity. */
internal const val STOP_TIMEOUT_MS = 5_000L

private const val REALTIME_CHECK_MS = 1_000L

internal fun Context.hasPermission(permission: String): Boolean = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

internal fun Context.hasPermissions(permissions: List<String>): Boolean = permissions.all(::hasPermission)

internal fun ticker(periodMs: Long): Flow<Unit> =
  flow {
    while (true) {
      emit(Unit)
      delay(periodMs)
    }
  }

/** Like delay(), but the time the phone spends asleep counts too. */
internal suspend fun delayRealtime(durationMs: Long) {
  val untilMs = SystemClock.elapsedRealtime() + durationMs
  while (SystemClock.elapsedRealtime() < untilMs) delay(REALTIME_CHECK_MS)
}

internal fun Context.nowAndOnBroadcast(vararg actions: String): Flow<Unit> =
  callbackFlow {
    val receiver =
      object : BroadcastReceiver() {
        override fun onReceive(
          context: Context,
          intent: Intent
        ) {
          trySend(Unit)
        }
      }
    val filter = IntentFilter().apply { actions.forEach(::addAction) }
    ContextCompat.registerReceiver(this@nowAndOnBroadcast, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    trySend(Unit)
    awaitClose { unregisterReceiver(receiver) }
  }

/** Runs callbacks in this scope. In a session, that puts them on the one thread that its state belongs to. */
internal fun CoroutineScope.callbackExecutor(): Executor = Executor { launch { it.run() } }

internal val Context.isLocationEnabled: Boolean get() = checkNotNull(getSystemService(LocationManager::class.java)).isLocationEnabled
