package dev.thomasbuilds.spectre

import android.Manifest
import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import dev.thomasbuilds.spectre.core.broadcasts
import dev.thomasbuilds.spectre.core.hasPermission
import dev.thomasbuilds.spectre.core.isLocationEnabled
import dev.thomasbuilds.spectre.monitor.ExposureReading
import dev.thomasbuilds.spectre.monitor.headline
import dev.thomasbuilds.spectre.monitor.reason
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch

private const val TAG = "MonitorService"
private const val NOTIFICATION_ID = 1
private const val QUIET_CHANNEL = "spectre_quiet"
private const val VISIBLE_CHANNEL = "spectre_visible"
private const val ACTION_STOP = "dev.thomasbuilds.spectre.action.SHUTDOWN"
private const val REFRESH_INTERVAL_MS = 5_000L

private val canSwipeAway = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

private data class NotificationContent(
  val exposure: ExposureReading,
  val appVisible: Boolean
)

class MonitorService : Service() {
  private val scope = MainScope()
  private var updates: Job? = null
  private var current = NotificationContent(ExposureReading.WarmingUp, appVisible = true)
  private val notifications by lazy { checkNotNull(getSystemService(NotificationManager::class.java)) }
  private val openApp by lazy {
    PendingIntent.getActivity(
      this,
      0,
      Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
      PendingIntent.FLAG_IMMUTABLE
    )
  }
  private val stop by lazy {
    PendingIntent.getService(this, 1, Intent(this, MonitorService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
  }

  private val isBackgroundNotificationShown: Boolean
    get() =
      notifications.areNotificationsEnabled() &&
        notifications.getNotificationChannel(VISIBLE_CHANNEL).importance != NotificationManager.IMPORTANCE_NONE

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onCreate() {
    super.onCreate()
    notifications.createNotificationChannels(
      listOf(
        channel(QUIET_CHANNEL, "Monitoring while Spectre is open", NotificationManager.IMPORTANCE_LOW),
        channel(VISIBLE_CHANNEL, "Monitoring in the background", NotificationManager.IMPORTANCE_DEFAULT)
      )
    )
  }

  override fun onStartCommand(
    intent: Intent?,
    flags: Int,
    startId: Int
  ): Int {
    if (intent?.action == ACTION_STOP) {
      updates?.cancel()
      checkNotNull(getSystemService(ActivityManager::class.java)).appTasks.forEach { it.finishAndRemoveTask() }
      stopSelf()
      return START_NOT_STICKY
    }
    startForeground(NOTIFICATION_ID, notification(current), foregroundServiceType())
    if (updates == null) {
      updates =
        scope.launch {
          contents().collect {
            if (it.appVisible || isBackgroundNotificationShown) {
              current = it
              notifications.notify(NOTIFICATION_ID, notification(it))
            } else {
              stopSelf()
            }
          }
        }
    }
    return START_NOT_STICKY
  }

  override fun onDestroy() {
    scope.cancel()
    super.onDestroy()
  }

  private fun contents(): Flow<NotificationContent> =
    combine(
      (application as SpectreApp)
        .monitor.exposure
        .map { it.total }
        .distinctUntilChanged()
        .throttleTotals(),
      ProcessLifecycleOwner
        .get()
        .lifecycle.currentStateFlow
        .map { it.isAtLeast(Lifecycle.State.STARTED) }
        .distinctUntilChanged(),
      broadcasts(NotificationManager.ACTION_APP_BLOCK_STATE_CHANGED, NotificationManager.ACTION_NOTIFICATION_CHANNEL_BLOCK_STATE_CHANGED)
    ) { exposure, appVisible, _ -> NotificationContent(exposure, appVisible) }

  private fun notification(content: NotificationContent): Notification =
    NotificationCompat
      .Builder(this, if (content.appVisible) QUIET_CHANNEL else VISIBLE_CHANNEL)
      .setSmallIcon(R.drawable.ic_notification)
      .setContentTitle(content.exposure.headline)
      .setContentText(listOfNotNull(content.exposure.reason, "Swipe to close app".takeIf { canSwipeAway }).joinToString(" · "))
      .setContentIntent(openApp)
      .setDeleteIntent(stop)
      .apply { if (!canSwipeAway) addAction(0, "Stop measuring", stop) }
      .setShowWhen(false)
      .setSilent(true)
      .setCategory(NotificationCompat.CATEGORY_SERVICE)
      .build()
}

internal fun Context.startMonitoring() {
  if (!isLocationEnabled || !hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)) return
  try {
    startForegroundService(Intent(this, MonitorService::class.java))
  } catch (e: IllegalStateException) {
    Log.w(TAG, "Android refused to start the service", e)
  } catch (e: SecurityException) {
    Log.w(TAG, "Foreground services are blocked for this app", e)
  }
}

private fun channel(
  id: String,
  name: String,
  importance: Int
) = NotificationChannel(id, name, importance).apply {
  description = "Continuous monitoring of ambient RF signals"
  setShowBadge(false)
  setSound(null, null)
}

private fun foregroundServiceType(): Int =
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
  } else {
    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
  }

// The total changes all the time, but a radio that was switched has to show at once.
@OptIn(ExperimentalCoroutinesApi::class)
private fun Flow<ExposureReading>.throttleTotals(): Flow<ExposureReading> {
  var nextTotalMs = 0L
  return transformLatest {
    if (it is ExposureReading.Measured) {
      delay(nextTotalMs - SystemClock.uptimeMillis())
      nextTotalMs = SystemClock.uptimeMillis() + REFRESH_INTERVAL_MS
    }
    emit(it)
  }
}
