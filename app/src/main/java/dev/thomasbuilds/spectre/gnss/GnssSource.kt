package dev.thomasbuilds.spectre.gnss

import android.annotation.SuppressLint
import android.content.Context
import android.location.GnssMeasurementRequest
import android.location.GnssMeasurementsEvent
import android.location.GnssStatus
import android.location.LocationListener
import android.location.LocationManager
import android.location.LocationRequest
import android.os.Build
import android.os.SystemClock
import dev.thomasbuilds.spectre.core.Source
import dev.thomasbuilds.spectre.core.SourceState
import dev.thomasbuilds.spectre.core.SourceStatus
import dev.thomasbuilds.spectre.core.callbackExecutor
import dev.thomasbuilds.spectre.core.statusFlow
import dev.thomasbuilds.spectre.core.ticker
import dev.thomasbuilds.spectre.core.whileOk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

private const val WARMUP_MS = 45_000L
private const val GPS_INTERVAL_MS = 2_000L
private const val PUBLISH_INTERVAL_MS = 5_000L
private const val EXPIRE_AFTER_MS = 20_000L
private const val RANGE_RATE_MAX_AGE_MS = 9_000L
private const val SPEED_OF_LIGHT_MPS = 299_792_458.0

// Some chips still report a rate they can't vouch for, with an uncertainty of 100 m/s or more.
private const val UNKNOWN_RATE_UNCERTAINTY_MPS = 100.0

class GnssSource(
  private val context: Context
) {
  private val locationManager = checkNotNull(context.getSystemService(LocationManager::class.java))
  private val lane = Dispatchers.IO.limitedParallelism(1)

  fun states(): Flow<SourceState<GnssSignal>> =
    context
      .statusFlow(Source.GNSS.permissions) { radioStatus() }
      .whileOk(Source.GNSS, WARMUP_MS) { session() }
      .flowOn(lane)

  private fun radioStatus(): SourceStatus =
    if (locationManager.hasProvider(LocationManager.GPS_PROVIDER)) SourceStatus.OK else SourceStatus.UNSUPPORTED

  @SuppressLint("MissingPermission")
  private fun session(): Flow<SourceState<GnssSignal>> =
    channelFlow {
      val executor = callbackExecutor()
      val rangeRates = RangeRates()
      var satellites = emptyList<GnssSignal>()
      var lastEpochMs = 0L

      fun publish() {
        val fresh = SystemClock.elapsedRealtime() - lastEpochMs <= EXPIRE_AFTER_MS
        trySend(SourceState(signals = if (fresh) satellites else emptyList()))
      }

      val statusCallback =
        object : GnssStatus.Callback() {
          override fun onSatelliteStatusChanged(status: GnssStatus) {
            satellites = status.toSignals(rangeRates)
            lastEpochMs = SystemClock.elapsedRealtime()
            publish()
          }
        }
      // The fixes are ignored, but without a request for them the chip may never mark a satellite as used in one.
      val locationListener = LocationListener { }
      val request = LocationRequest.Builder(GPS_INTERVAL_MS).setQuality(LocationRequest.QUALITY_HIGH_ACCURACY).build()
      try {
        locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, request, executor, locationListener)
        locationManager.registerGnssStatusCallback(executor, statusCallback)
        locationManager.registerGnssMeasurementsCallback(measurementRequest(), executor, rangeRates)
        launch { ticker(PUBLISH_INTERVAL_MS).collect { publish() } }
        awaitClose()
      } finally {
        locationManager.removeUpdates(locationListener)
        locationManager.unregisterGnssStatusCallback(statusCallback)
        locationManager.unregisterGnssMeasurementsCallback(rangeRates)
      }
    }

  private fun measurementRequest(): GnssMeasurementRequest =
    GnssMeasurementRequest
      .Builder()
      .apply { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) setIntervalMillis(GPS_INTERVAL_MS.toInt()) }
      .build()

  private data class SatelliteId(
    val constellation: Constellation,
    val svid: Int
  )

  private class RangeRates : GnssMeasurementsEvent.Callback() {
    private class Reading(
      val metersPerSecond: Float,
      val atMs: Long
    )

    private val readings = HashMap<SatelliteId, Reading>()

    override fun onGnssMeasurementsReceived(event: GnssMeasurementsEvent) {
      val clock = event.clock
      if (!clock.hasDriftNanosPerSecond()) return
      val driftMps = clock.driftNanosPerSecond * 1e-9 * SPEED_OF_LIGHT_MPS
      val now = SystemClock.elapsedRealtime()
      event.measurements
        .filter { it.pseudorangeRateUncertaintyMetersPerSecond < UNKNOWN_RATE_UNCERTAINTY_MPS }
        .forEach {
          readings[SatelliteId(constellationOf(it.constellationType), it.svid)] =
            Reading((it.pseudorangeRateMetersPerSecond - driftMps).toFloat(), now)
        }
    }

    fun metersPerSecond(id: SatelliteId): Float? =
      readings[id]?.takeIf { SystemClock.elapsedRealtime() - it.atMs <= RANGE_RATE_MAX_AGE_MS }?.metersPerSecond
  }

  private fun GnssStatus.toSignals(rangeRates: RangeRates): List<GnssSignal> =
    (0..<satelliteCount)
      // The chip also lists satellites it is only searching for, with a C/N0 of 0.
      .filter { getCn0DbHz(it) > 0f || usedInFix(it) }
      .groupBy { SatelliteId(constellationOf(getConstellationType(it)), getSvid(it)) }
      .map { (id, indices) ->
        val strongestFirst = indices.sortedByDescending(::getCn0DbHz)
        // Exactly (0°, 0°) means the satellite's position is not known yet.
        val locatedIndex = strongestFirst.firstOrNull { getElevationDegrees(it) != 0f || getAzimuthDegrees(it) != 0f }
        GnssSignal(
          constellation = id.constellation,
          svid = id.svid,
          cn0DbHz = getCn0DbHz(strongestFirst.first()),
          elevationDeg = locatedIndex?.let(::getElevationDegrees),
          azimuthDeg = locatedIndex?.let(::getAzimuthDegrees),
          rangeRateMps = rangeRates.metersPerSecond(id),
          hasEphemeris = indices.any(::hasEphemerisData),
          hasAlmanac = indices.any(::hasAlmanacData),
          bands = strongestFirst.map { band(id, it) }
        )
      }

  private fun GnssStatus.band(
    id: SatelliteId,
    index: Int
  ): GnssBandReading {
    val carrierMhz = if (hasCarrierFrequencyHz(index)) getCarrierFrequencyHz(index) / 1e6 else null
    return GnssBandReading(
      name = carrierMhz?.let { bandName(id.constellation, id.svid, it) },
      carrierMhz = carrierMhz?.toFloat(),
      cn0DbHz = getCn0DbHz(index),
      usedInFix = usedInFix(index)
    )
  }
}

private fun constellationOf(type: Int): Constellation =
  when (type) {
    GnssStatus.CONSTELLATION_GPS -> Constellation.GPS
    GnssStatus.CONSTELLATION_GLONASS -> Constellation.GLONASS
    GnssStatus.CONSTELLATION_GALILEO -> Constellation.GALILEO
    GnssStatus.CONSTELLATION_BEIDOU -> Constellation.BEIDOU
    GnssStatus.CONSTELLATION_QZSS -> Constellation.QZSS
    GnssStatus.CONSTELLATION_IRNSS -> Constellation.IRNSS
    GnssStatus.CONSTELLATION_SBAS -> Constellation.SBAS
    else -> Constellation.UNKNOWN
  }
