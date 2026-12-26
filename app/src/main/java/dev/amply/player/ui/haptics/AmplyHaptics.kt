package dev.amply.player.ui.haptics

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View

/**
 * Selective, meaningful haptics for Amply.
 * No buzz on every tap — crisp clicks only where they matter:
 * Scrub, Skip, and Favorite.
 * All Vibrator calls are guarded against SecurityException / missing hardware.
 */
object AmplyHaptics {
    enum class Event {
        SCRUB,
        SKIP,
        FAVORITE
    }

    @Volatile
    var enabled: Boolean = true

    private fun getVibrator(context: Context): Vibrator? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }.getOrNull()

    private fun isSystemHapticsEnabled(view: View): Boolean =
        runCatching {
            val viewFlag = view.isHapticFeedbackEnabled
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                viewFlag
            } else {
                @Suppress("DEPRECATION")
                val sysFlag = android.provider.Settings.System.getInt(
                    view.context.contentResolver,
                    android.provider.Settings.System.HAPTIC_FEEDBACK_ENABLED,
                    1
                ) != 0
                viewFlag && sysFlag
            }
        }.getOrDefault(true)

    private fun dispatchEffect(vibrator: Vibrator, effect: VibrationEffect) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val attrs = android.os.VibrationAttributes.createForUsage(
                android.os.VibrationAttributes.USAGE_TOUCH
            )
            vibrator.vibrate(effect, attrs)
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(effect)
        }
    }

    private fun safeVibrate(view: View, fallbackFlag: Int, block: (Vibrator) -> Unit) {
        if (!enabled || !isSystemHapticsEnabled(view)) return
        val vibrator = getVibrator(view.context)
        val vibrated = if (vibrator != null && runCatching { vibrator.hasVibrator() }.getOrDefault(false)) {
            runCatching {
                block(vibrator)
                true
            }.getOrDefault(false)
        } else {
            false
        }
        if (!vibrated) {
            runCatching { view.performHapticFeedback(fallbackFlag) }
        }
    }

    fun scrubTick(view: View, amplitudeNorm: Float) {
        if (!enabled || !isSystemHapticsEnabled(view)) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            safeVibrate(view, HapticFeedbackConstants.CLOCK_TICK) { vibrator ->
                val strength = (amplitudeNorm.coerceIn(0f, 1f) * 255f).toInt().coerceIn(28, 255)
                val effect = if (vibrator.hasAmplitudeControl()) {
                    VibrationEffect.createOneShot(12L, strength)
                } else {
                    VibrationEffect.createOneShot(10L, VibrationEffect.DEFAULT_AMPLITUDE)
                }
                dispatchEffect(vibrator, effect)
            }
            return
        }
        runCatching { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
    }

    fun skip(view: View) {
        if (!enabled || !isSystemHapticsEnabled(view)) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            safeVibrate(view, HapticFeedbackConstants.KEYBOARD_TAP) { vibrator ->
                dispatchEffect(vibrator, VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
            }
            return
        }
        runCatching { view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
    }

    fun favorite(view: View, isNowFavorite: Boolean) {
        if (!enabled || !isSystemHapticsEnabled(view)) return
        val confirmFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.KEYBOARD_TAP
        }
        val fallbackFlag = if (isNowFavorite) confirmFlag else HapticFeedbackConstants.CLOCK_TICK
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            safeVibrate(view, fallbackFlag) { vibrator ->
                val effectId = if (isNowFavorite) {
                    VibrationEffect.EFFECT_HEAVY_CLICK
                } else {
                    VibrationEffect.EFFECT_TICK
                }
                dispatchEffect(vibrator, VibrationEffect.createPredefined(effectId))
            }
            return
        }
        runCatching { view.performHapticFeedback(fallbackFlag) }
    }

    fun lightTap(view: View) {
        runCatching { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
    }

    fun confirm(view: View) {
        val flag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.KEYBOARD_TAP
        }
        runCatching { view.performHapticFeedback(flag) }
    }
}
