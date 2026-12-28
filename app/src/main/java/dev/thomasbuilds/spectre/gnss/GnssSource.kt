package dev.thomasbuilds.spectre.gnss

import android.annotation.SuppressLint
import android.content.Context
import android.location.GnssClock
import android.location.GnssMeasurementsEvent
import android.location.GnssStatus
import android.location.LocationListener
import android.location.LocationManager
import android.location.LocationRequest
import dev.thomasbuilds.spectre.core.Source
import dev.thomasbuilds.spectre.core.SourceState
import dev.thomasbuilds.spectre.core.SourceStatus
import dev.thomasbuilds.spectre.core.callbackExecutor
import dev.thomasbuilds.spectre.core.elapsedRealtime
import dev.thomasbuilds.spectre.core.statusFlow
import dev.thomasbuilds.spectre.core.ticker
import dev.thomasbuilds.spectre.core.whileOk
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private val WARMUP = 45.seconds
private val PUBLISH_INTERVAL = 5.seconds
private val EXPIRE_AFTER = 20.seconds
private val RANGE_RATE_MAX_AGE = 5.seconds
private const val GPS_INTERVAL_MS = 2_000L
private const val SPEED_OF_LIGHT_MPS = 299_792_458.0
private const val UNKNOWN_RATE_UNCERTAINTY_MPS = 100.0

// Phones' clocks drift by less than 3,000. Far more means that the chip is still setting its clock, as at the first fix.
private val DRIFT_RANGE_NANOS_PER_SECOND = -10_000.0..10_000.0

class GnssSource(private val context: Context) {
  private val locationManager = checkNotNull(context.getSystemService(LocationManager::class.java))

  fun states(): Flow<SourceState<GnssSignal>> = context
    .statusFlow(Source.GNSS.permissions) { radioStatus() }
    .whileOk(Source.GNSS, WARMUP) { session() }

  private fun radioStatus(): SourceStatus =
    if (locationManager.hasProvider(LocationManager.GPS_PROVIDER)) SourceStatus.OK else SourceStatus.UNSUPPORTED

  @SuppressLint("MissingPermission")
  private fun session(): Flow<SourceState<GnssSignal>> = channelFlow {
    val executor = callbackExecutor()
    val rangeRates = RangeRates()
    var satellites = emptyList<GnssSignal>()
    var lastEpochAt = Duration.ZERO

    fun publish() {
      val fresh = elapsedRealtime() - lastEpochAt <= EXPIRE_AFTER
      trySend(SourceState(signals = if (fresh) satellites else emptyList()))
    }

    val statusCallback = object : GnssStatus.Callback() {
      override fun onSatelliteStatusChanged(status: GnssStatus) {
        satellites = status.toSignals(rangeRates)
        lastEpochAt = elapsedRealtime()
        publish()
      }
    }

    // Without a request for fixes, the chip may never mark a satellite as used in one.
    val locationListener = LocationListener { }
    val request = LocationRequest.Builder(GPS_INTERVAL_MS).setQuality(LocationRequest.QUALITY_HIGH_ACCURACY).build()

    try {
      locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, request, executor, locationListener)
      locationManager.registerGnssStatusCallback(executor, statusCallback)
      locationManager.registerGnssMeasurementsCallback(executor, rangeRates)
      launch { ticker(PUBLISH_INTERVAL).collect { publish() } }
      awaitClose()
    } finally {
      locationManager.removeUpdates(locationListener)
      locationManager.unregisterGnssStatusCallback(statusCallback)
      locationManager.unregisterGnssMeasurementsCallback(rangeRates)
    }
  }

  private data class SatelliteId(val constellation: Constellation, val svid: Int)

  private class RangeRates : GnssMeasurementsEvent.Callback() {
    private class Reading(val metersPerSecond: Float, val measuredAt: Duration)

    private val readings = HashMap<SatelliteId, Reading>()
    private var lastClock: GnssClock? = null

    override fun onGnssMeasurementsReceived(event: GnssMeasurementsEvent) {
      val clock = event.clock.takeIf { it.hasDriftNanosPerSecond() }
      val last = lastClock
      lastClock = clock
      if (clock == null || last == null) return
      val drift = clock.driftNanosPerSecondSince(last)
      if (drift !in DRIFT_RANGE_NANOS_PER_SECOND) return
      val driftMps = drift * 1e-9 * SPEED_OF_LIGHT_MPS
      val now = elapsedRealtime()

      event.measurements
        .filter { it.pseudorangeRateUncertaintyMetersPerSecond < UNKNOWN_RATE_UNCERTAINTY_MPS }
        .forEach {
          readings[SatelliteId(constellationOf(it.constellationType), it.svid)] =
            Reading((it.pseudorangeRateMetersPerSecond - driftMps).toFloat(), now)
        }
    }

    fun metersPerSecond(id: SatelliteId): Float? =
      readings[id]?.takeIf { elapsedRealtime() - it.measuredAt <= RANGE_RATE_MAX_AGE }?.metersPerSecond
  }

  private fun GnssStatus.toSignals(rangeRates: RangeRates): List<GnssSignal> = (0..<satelliteCount)
    // At a C/N0 of 0, the chip is still searching for the satellite. roundToInt() throws on NaN.
    .filter { getCn0DbHz(it) > 0f || (usedInFix(it) && !getCn0DbHz(it).isNaN()) }
    .groupBy { SatelliteId(constellationOf(getConstellationType(it)), getSvid(it)) }
    .map { (id, indices) ->
      val strongestFirst = indices.sortedByDescending(::getCn0DbHz)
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

  private fun GnssStatus.band(id: SatelliteId, index: Int): GnssBandReading {
    val carrierMhz = if (hasCarrierFrequencyHz(index)) getCarrierFrequencyHz(index) / 1e6 else null

    return GnssBandReading(
      name = carrierMhz?.let { bandName(id.constellation, id.svid, it) },
      carrierMhz = carrierMhz?.toFloat(),
      cn0DbHz = getCn0DbHz(index),
      usedInFix = usedInFix(index)
    )
  }
}

/** The chip in the Pixel 9 and 10 reports the change since its last measurement, which isn't always a second ago. */
private fun GnssClock.driftNanosPerSecondSince(last: GnssClock): Double {
  val change = fullBiasNanos - last.fullBiasNanos + biasNanos - last.biasNanos
  val isPerMeasurement = abs(driftNanosPerSecond - change) < 2
  return if (isPerMeasurement) driftNanosPerSecond * 1e9 / (timeNanos - last.timeNanos) else driftNanosPerSecond
}

private fun constellationOf(type: Int): Constellation = when (type) {
  GnssStatus.CONSTELLATION_GPS -> Constellation.GPS
  GnssStatus.CONSTELLATION_GLONASS -> Constellation.GLONASS
  GnssStatus.CONSTELLATION_GALILEO -> Constellation.GALILEO
  GnssStatus.CONSTELLATION_BEIDOU -> Constellation.BEIDOU
  GnssStatus.CONSTELLATION_QZSS -> Constellation.QZSS
  GnssStatus.CONSTELLATION_IRNSS -> Constellation.IRNSS
  GnssStatus.CONSTELLATION_SBAS -> Constellation.SBAS
  else -> Constellation.UNKNOWN
}
