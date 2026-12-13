package com.wwwescape.batterymanager.data.history

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.wwwescape.batterymanager.data.usage.UsageReader
import com.wwwescape.batterymanager.data.usage.totalMillis
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** The battery right now. */
data class BatteryNow(
    val level: Int = 0,
    val charging: Boolean = false,
    val full: Boolean = false,
    val temperatureC: Float = 0f,
    val voltageMv: Int = 0,
    /** Signed on most phones (negative: discharging), in mA. Null when not reported. */
    val currentMa: Int? = null,
    val chargeUah: Long? = null,
    val healthGood: Boolean = true,
    /** Full charge cycles so far; Android 14+. */
    val cycles: Int? = null,
    /** Android's own forecast, when it has one: until empty, or until full while charging. */
    val forecastMillis: Long? = null,
)

object BatteryReader {

    private val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)

    fun now(context: Context): BatteryNow {
        val sticky = ContextCompat.registerReceiver(
            context.applicationContext, null, filter, ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        return sticky?.let { parse(context, it) } ?: BatteryNow()
    }

    /** Live readings while collected. Driven by Android's broadcasts; polls nothing. */
    fun updates(context: Context): Flow<BatteryNow> = callbackFlow {
        val app = context.applicationContext
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                trySend(parse(app, intent))
            }
        }
        ContextCompat.registerReceiver(app, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            ?.let { trySend(parse(app, it)) }
        awaitClose { app.unregisterReceiver(receiver) }
    }

    private fun parse(context: Context, intent: Intent): BatteryNow {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        // "Plugged" rather than "charging": a phone holding at 80% on the charger isn't draining.
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        val manager = context.getSystemService(BatteryManager::class.java)
        val health = intent.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)
        return BatteryNow(
            level = if (level >= 0 && scale > 0) level * 100 / scale else 0,
            charging = plugged,
            full = status == BatteryManager.BATTERY_STATUS_FULL,
            temperatureC = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f,
            voltageMv = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0),
            currentMa = manager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
                ?.takeUnless { it == Int.MIN_VALUE || it == 0 }
                // Documented as µA, but some phones report mA.
                ?.let { if (kotlin.math.abs(it) > 10_000) it / 1000 else it },
            chargeUah = manager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
                ?.takeIf { it > 0 }?.toLong(),
            healthGood = health == BatteryManager.BATTERY_HEALTH_GOOD || health == BatteryManager.BATTERY_HEALTH_UNKNOWN,
            cycles = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                intent.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1).takeIf { it > 0 }
            } else {
                null
            },
            forecastMillis = forecast(context, manager, plugged),
        )
    }

    private fun forecast(context: Context, manager: BatteryManager?, plugged: Boolean): Long? = runCatching {
        when {
            plugged && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> manager?.computeChargeTimeRemaining()?.takeIf { it > 0 }
            !plugged && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                context.getSystemService(PowerManager::class.java)?.batteryDischargePrediction?.toMillis()?.takeIf { it > 0 }
            else -> null
        }
    }.getOrNull()
}

/** Takes one reading and appends it to the [SampleStore]. */
object Sampler {

    private const val MIN_SPACING = 60_000L
    private val lock = Any()

    fun capture(context: Context): Sample? = synchronized(lock) {
        val now = System.currentTimeMillis()
        val last = SampleStore.last(context)
        if (last != null && now - last.at in 0 until MIN_SPACING) return null
        val battery = BatteryReader.now(context)
        val screenOn = last
            ?.takeIf { now - it.at in 1..Drain.MAX_GAP }
            ?.let { UsageReader.timeline(context, it.at, now, lookback = 60L * 60 * 1000)?.screenOn?.totalMillis() }
            ?: -1L
        val sample = Sample(
            at = now,
            level = battery.level,
            chargeUah = battery.chargeUah,
            charging = battery.charging,
            temperatureC = battery.temperatureC,
            screenOnMillis = screenOn,
        )
        SampleStore.append(context, sample)
        sample
    }
}
