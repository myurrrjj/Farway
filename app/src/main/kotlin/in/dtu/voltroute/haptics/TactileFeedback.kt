package `in`.dtu.voltroute.haptics

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

enum class TactileCue {
    TICK,
    CONFIRM,
    SUCCESS_TRIAD,
    CONGESTION_WARN
}

object TactileEngine {
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun trigger(cue: TactileCue) {
        val ctx = appContext ?: return
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        } ?: return

        if (!vibrator.hasVibrator()) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val comp = VibrationEffect.startComposition()
            when (cue) {
                TactileCue.TICK -> comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.55f)
                TactileCue.CONFIRM -> comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.85f)
                TactileCue.SUCCESS_TRIAD -> {
                    comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.7f)
                    comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f, 45)
                }
                TactileCue.CONGESTION_WARN -> {
                    comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 0.9f)
                    comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 0.7f, 80)
                }
            }
            vibrator.vibrate(comp.compose())
        } else {
            val ms = when (cue) {
                TactileCue.TICK -> 12L
                TactileCue.CONFIRM -> 24L
                TactileCue.SUCCESS_TRIAD -> 40L
                TactileCue.CONGESTION_WARN -> 60L
            }
            vibrator.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }
}
