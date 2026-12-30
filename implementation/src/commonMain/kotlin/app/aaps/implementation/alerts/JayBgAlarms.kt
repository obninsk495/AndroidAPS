package app.aaps.implementation.alerts

import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag
import app.aaps.core.interfaces.notifications.AlarmSound
import app.aaps.core.interfaces.notifications.NotificationAction
import app.aaps.core.interfaces.notifications.NotificationId
import app.aaps.core.interfaces.notifications.NotificationLevel
import app.aaps.core.interfaces.notifications.NotificationManager
import app.aaps.core.interfaces.profile.ProfileUtil
import app.aaps.core.interfaces.resources.TextResolver
import app.aaps.core.interfaces.utils.DateUtil
import app.aaps.core.keys.BooleanKey
import app.aaps.core.keys.IntKey
import app.aaps.core.keys.KeysStrings
import app.aaps.core.keys.StringKey
import app.aaps.core.keys.UnitDoubleKey
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.core.keys.interfaces.TextRef
import app.aaps.core.keys.interfaces.TextRef.Companion.withArgs
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Fork addition (Сахарок): the client's own BG alarms.
 *
 * The client used to rely only on the alarms the Nightscout server pushes. Those depend on the server
 * being configured and on the push arriving while the app is awake, and in practice a low of 2.8 went
 * by without a sound. This class looks at the newest reading this phone already has, compares it with
 * the thresholds in the client's own settings, and rings through the same [NotificationManager] path
 * every other alarm in the app uses (URGENT level, looping sound, in-app card, system notification).
 *
 * It only reads glucose and posts notifications. It sends nothing to the master and changes no therapy.
 *
 * Behaviour:
 * - one notification for the low side and one for the high side, so a low never hides a high or the
 *   other way round (they cannot both be true anyway);
 * - the urgent level wins over the plain one and escalates at once: a low that turns into an urgent low
 *   rings again straight away;
 * - after the user dismisses the card, it rings again after the repeat interval while BG is still past
 *   the threshold; while the card is still up nothing is re-posted, so the sound is not restarted;
 * - the card offers "snooze 15 / 30 / 60 min", which silences that side for that long;
 * - back inside the thresholds by a small margin (hysteresis, see [HYSTERESIS_MGDL]), the card is removed;
 * - a reading older than [STALE] is ignored here: the stale-data alarm covers that case, and ringing on
 *   an old value would be wrong in both directions.
 */
@SingleIn(AppScope::class)
@Inject
class JayBgAlarms(
    private val aapsLogger: AAPSLogger,
    private val persistenceLayer: PersistenceLayer,
    private val notificationManager: NotificationManager,
    private val preferences: Preferences,
    private val profileUtil: ProfileUtil,
    private val rh: TextResolver,
    private val dateUtil: DateUtil
) {

    private enum class Side(val id: NotificationId) { LOW(NotificationId.JAY_BG_LOW_ALARM), HIGH(NotificationId.JAY_BG_HIGH_ALARM) }

    /** 0 = nothing, 1 = plain, 2 = urgent. */
    private val activeLevel = mutableMapOf(Side.LOW to 0, Side.HIGH to 0)
    private val nextRing = mutableMapOf(Side.LOW to 0L, Side.HIGH to 0L)

    /** The periodic check and a "snooze" tap from the UI both touch the state above. */
    private val mutex = Mutex()
    private var scope: CoroutineScope? = null

    fun start(scope: CoroutineScope) {
        this.scope = scope
        scope.launch {
            // Let the first Nightscout round land before judging the newest reading.
            delay(START_DELAY)
            while (isActive) {
                try {
                    check()
                } catch (e: Exception) {
                    aapsLogger.error(LTag.NOTIFICATION, "BG alarm check failed", e)
                }
                delay(INTERVAL)
            }
        }
    }

    suspend fun check() = mutex.withLock { checkLocked() }

    private suspend fun checkLocked() {
        if (!preferences.get(BooleanKey.JayBgAlarms)) {
            clear(Side.LOW)
            clear(Side.HIGH)
            return
        }
        val gv = persistenceLayer.getLastGlucoseValue()
        val now = dateUtil.now()
        if (gv == null || now - gv.timestamp > STALE.inWholeMilliseconds) {
            clear(Side.LOW)
            clear(Side.HIGH)
            return
        }
        val bg = gv.value // mg/dL, for the text
        // Compared in the user's unit, like LastBgDataImpl: the thresholds come back from
        // Preferences already converted to the current unit.
        val v = profileUtil.fromMgdlToUnits(bg)

        val lowLevel = when {
            preferences.get(BooleanKey.JayBgAlarmUrgentLow) && v < preferences.get(UnitDoubleKey.JayBgAlarmUrgentLowMark) -> 2
            preferences.get(BooleanKey.JayBgAlarmLow) && v < preferences.get(UnitDoubleKey.JayBgAlarmLowMark)             -> 1
            else                                                                                                            -> 0
        }
        val highLevel = when {
            preferences.get(BooleanKey.JayBgAlarmUrgentHigh) && v > preferences.get(UnitDoubleKey.JayBgAlarmUrgentHighMark) -> 2
            preferences.get(BooleanKey.JayBgAlarmHigh) && v > preferences.get(UnitDoubleKey.JayBgAlarmHighMark)             -> 1
            else                                                                                                              -> 0
        }
        // Hysteresis: a 1-minute sensor wobbles around a threshold, and without a margin an alarm
        // that cleared at 4.1 would ring again at 3.9 the next minute. A side that is active stays
        // active until BG is clearly back, HYSTERESIS past the nearest enabled threshold.
        val margin = profileUtil.fromMgdlToUnits(HYSTERESIS_MGDL)
        val lowMark = maxOf(
            if (preferences.get(BooleanKey.JayBgAlarmLow)) preferences.get(UnitDoubleKey.JayBgAlarmLowMark) else Double.NEGATIVE_INFINITY,
            if (preferences.get(BooleanKey.JayBgAlarmUrgentLow)) preferences.get(UnitDoubleKey.JayBgAlarmUrgentLowMark) else Double.NEGATIVE_INFINITY
        )
        val highMark = minOf(
            if (preferences.get(BooleanKey.JayBgAlarmHigh)) preferences.get(UnitDoubleKey.JayBgAlarmHighMark) else Double.POSITIVE_INFINITY,
            if (preferences.get(BooleanKey.JayBgAlarmUrgentHigh)) preferences.get(UnitDoubleKey.JayBgAlarmUrgentHighMark) else Double.POSITIVE_INFINITY
        )
        val holdLow = lowLevel == 0 && (activeLevel[Side.LOW] ?: 0) > 0 && v < lowMark + margin
        val holdHigh = highLevel == 0 && (activeLevel[Side.HIGH] ?: 0) > 0 && v > highMark - margin
        if (!holdLow) update(Side.LOW, lowLevel, bg, now)
        if (!holdHigh) update(Side.HIGH, highLevel, bg, now)
    }

    private fun update(side: Side, level: Int, bg: Double, now: Long) {
        if (level == 0) {
            clear(side)
            return
        }
        val showing = notificationManager.notifications.value.any { it.id == side.id }
        val escalated = level > (activeLevel[side] ?: 0)
        val due = now >= (nextRing[side] ?: 0L)
        // A card that is still up keeps ringing on its own; re-posting would only restart the sound.
        if (!escalated && (showing || !due)) return

        val textRef = textFor(side, level).withArgs(profileUtil.fromMgdlToStringInUnits(bg))
        val text = rh.gs(textRef)
        // The TextRef overload: the two String overloads differ only in defaulted parameters, so a
        // call naming none of those would be ambiguous.
        notificationManager.post(
            id = side.id,
            textRef = textRef,
            level = NotificationLevel.URGENT,
            sound = soundFor(level),
            actions = SNOOZE.map { (minutes, label) -> NotificationAction(label) { snooze(side, minutes) } }
        )
        activeLevel[side] = level
        nextRing[side] = now + preferences.get(IntKey.JayBgAlarmRepeat).toLong() * 60_000L
        aapsLogger.debug(LTag.NOTIFICATION, "BG alarm ${side.name} level $level: $text")
    }

    /**
     * "Snooze N min" on the card: silence this side for N minutes. A worse level still rings at once
     * (see [update]: escalation ignores the snooze), so snoozing a low never hides an urgent low.
     */
    private fun snooze(side: Side, minutes: Int) {
        // Stop the sound at once, then record the snooze under the lock the periodic check uses.
        notificationManager.dismiss(side.id)
        val until = dateUtil.now() + minutes * 60_000L
        val s = scope
        if (s == null) {
            nextRing[side] = until
        } else {
            s.launch { mutex.withLock { nextRing[side] = until } }
        }
        aapsLogger.debug(LTag.NOTIFICATION, "BG alarm ${side.name} snoozed for $minutes min")
    }

    private fun clear(side: Side) {
        if ((activeLevel[side] ?: 0) != 0) notificationManager.dismiss(side.id)
        activeLevel[side] = 0
        nextRing[side] = 0L
    }

    private fun textFor(side: Side, level: Int): TextRef = when (side) {
        Side.LOW  -> if (level == 2) KeysStrings.jay_alarm_text_urgent_low else KeysStrings.jay_alarm_text_low
        Side.HIGH -> if (level == 2) KeysStrings.jay_alarm_text_urgent_high else KeysStrings.jay_alarm_text_high
    }

    private fun soundFor(level: Int): AlarmSound {
        val name = preferences.get(if (level == 2) StringKey.JayBgAlarmSoundUrgent else StringKey.JayBgAlarmSound)
        return when (name) {
            "urgentalarm" -> AlarmSound.URGENT_ALARM
            "error"       -> AlarmSound.ERROR
            "boluserror"  -> AlarmSound.BOLUS_ERROR
            "eatreminder" -> AlarmSound.EAT_REMINDER
            else          -> AlarmSound.ALARM
        }
    }

    private companion object {

        val INTERVAL = 30.seconds
        val START_DELAY = 30.seconds
        val STALE = 15.minutes
        const val HYSTERESIS_MGDL = 5.0 // about 0.3 mmol/L
        val SNOOZE = listOf(
            15 to KeysStrings.jay_snooze_15,
            30 to KeysStrings.jay_snooze_30,
            60 to KeysStrings.jay_snooze_60
        )
    }
}
