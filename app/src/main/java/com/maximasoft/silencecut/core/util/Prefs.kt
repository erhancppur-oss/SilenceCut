package com.maximasoft.silencecut.core.util

import android.content.Context
import com.maximasoft.silencecut.domain.model.Preset
import com.maximasoft.silencecut.domain.model.SilenceSettings

/** Remembers the last mode and advanced values between files. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("prefs", Context.MODE_PRIVATE)

    var preset: Preset
        get() = runCatching { Preset.valueOf(sp.getString("preset", null)!!) }.getOrDefault(Preset.NORMAL)
        set(v) = sp.edit().putString("preset", v.name).apply()

    var settings: SilenceSettings
        get() = SilenceSettings(
            thresholdDb = sp.getFloat("threshold", SilenceSettings.DEFAULT_THRESHOLD_DB),
            minSilenceMs = sp.getInt("minSilence", preset.minSilenceMs),
            paddingMs = sp.getInt("padding", SilenceSettings.DEFAULT_PADDING_MS),
            autoThreshold = sp.getBoolean("auto", false),
        )
        set(v) = sp.edit()
            .putFloat("threshold", v.thresholdDb)
            .putInt("minSilence", v.minSilenceMs)
            .putInt("padding", v.paddingMs)
            .putBoolean("auto", v.autoThreshold)
            .apply()
}
