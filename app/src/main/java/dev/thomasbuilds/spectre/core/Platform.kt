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
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** Long enough for a rotation, so that a flow doesn't stop and start again with the activity. */
internal val STOP_TIMEOUT = 5.seconds

private val REALTIME_CHECK_INTERVAL = 1.seconds

internal fun Context.hasPermission(permission: String): Boolean = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

internal fun Context.hasPermissions(permissions: List<String>): Boolean = permissions.all(::hasPermission)

internal val Context.isLocationEnabled: Boolean get() = checkNotNull(getSystemService(LocationManager::class.java)).isLocationEnabled

internal fun ticker(period: Duration): Flow<Unit> = flow {
  while (true) {
    emit(Unit)
    delay(period)
  }
}

/** The time since the phone started, asleep or not. */
internal fun elapsedRealtime(): Duration = SystemClock.elapsedRealtime().milliseconds

/** Like [elapsedRealtime], but without the time the phone was asleep. */
internal fun uptime(): Duration = SystemClock.uptimeMillis().milliseconds

/** Like delay(), but the time the phone spends asleep counts too. */
internal suspend fun delayRealtime(duration: Duration) {
  val end = elapsedRealtime() + duration
  while (elapsedRealtime() < end) delay(REALTIME_CHECK_INTERVAL)
}

internal fun Context.nowAndOnBroadcast(vararg actions: String): Flow<Unit> = callbackFlow {
  val receiver = object : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
      trySend(Unit)
    }
  }

  val filter = IntentFilter().apply { actions.forEach(::addAction) }
  ContextCompat.registerReceiver(this@nowAndOnBroadcast, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
  trySend(Unit)
  awaitClose { unregisterReceiver(receiver) }
}

/** Runs callbacks in this scope. In a session, they take turns with everything else that uses its state. */
internal fun CoroutineScope.callbackExecutor(): Executor = Executor { launch { it.run() } }
