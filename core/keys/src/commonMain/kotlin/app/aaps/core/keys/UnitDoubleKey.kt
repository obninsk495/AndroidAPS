package app.aaps.core.keys

import app.aaps.core.keys.interfaces.BooleanPreferenceKey
import app.aaps.core.keys.interfaces.SyncChannel
import app.aaps.core.keys.interfaces.SyncDirection
import app.aaps.core.keys.interfaces.SyncSpec
import app.aaps.core.keys.interfaces.TextRef
import app.aaps.core.keys.interfaces.UnitDoublePreferenceKey

enum class UnitDoubleKey(
    override val key: String,
    override val defaultValue: Double,
    override val minMgdl: Int,
    override val maxMgdl: Int,
    override val title: TextRef,
    override val summary: TextRef? = null,
    override val preferenceType: PreferenceType = PreferenceType.TEXT_FIELD,
    override val defaultedBySM: Boolean = false,
    override val dependency: BooleanPreferenceKey? = null,
    override val sync: SyncSpec? = null
) : UnitDoublePreferenceKey {

    OverviewLowMark(key = "low_mark", defaultValue = 72.0, minMgdl = 25, maxMgdl = 160, title = KeysStrings.pref_title_low_mark, sync = SyncSpec(SyncChannel.Cold, SyncDirection.Bidirectional)),
    OverviewHighMark(key = "high_mark", defaultValue = 180.0, minMgdl = 90, maxMgdl = 250, title = KeysStrings.pref_title_high_mark, sync = SyncSpec(SyncChannel.Cold, SyncDirection.Bidirectional)),
    ApsLgsThreshold(
        key = "lgsThreshold",
        defaultValue = 65.0,
        minMgdl = 60,
        maxMgdl = 100,
        title = KeysStrings.pref_title_lgs_threshold,
        summary = KeysStrings.lgs_threshold_summary,
        defaultedBySM = true,
        dependency = BooleanKey.ApsUseDynamicSensitivity,
        sync = SyncSpec(SyncChannel.Cold, SyncDirection.Bidirectional)
    ),

    // Fork (Сахарок): thresholds of the client's own BG alarms. Stored in mg/dL, shown in the user's unit.
    JayBgAlarmUrgentLowMark(key = "jay_bg_alarm_urgent_low_mark", defaultValue = 63.0, minMgdl = 40, maxMgdl = 90, title = KeysStrings.pref_title_jay_alarm_urgent_low_mark),
    JayBgAlarmLowMark(key = "jay_bg_alarm_low_mark", defaultValue = 72.0, minMgdl = 50, maxMgdl = 120, title = KeysStrings.pref_title_jay_alarm_low_mark),
    JayBgAlarmHighMark(key = "jay_bg_alarm_high_mark", defaultValue = 180.0, minMgdl = 120, maxMgdl = 300, title = KeysStrings.pref_title_jay_alarm_high_mark),
    JayBgAlarmUrgentHighMark(key = "jay_bg_alarm_urgent_high_mark", defaultValue = 216.0, minMgdl = 150, maxMgdl = 400, title = KeysStrings.pref_title_jay_alarm_urgent_high_mark)
    ;

}
