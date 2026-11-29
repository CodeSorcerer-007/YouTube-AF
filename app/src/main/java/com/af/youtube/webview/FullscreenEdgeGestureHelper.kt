package com.af.youtube.webview

import android.content.Context
import android.media.AudioManager
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Shared edge vertical drag handler for fullscreen left-edge brightness and right-edge volume
 * gestures. Used by both [YouTubeWebView] and the native HTML5 custom-view container so both
 * fullscreen paths feel identical without swallowing edge taps or Edge-Back swipes.
 */
internal class FullscreenEdgeGestureHelper(
    private val hostView: View,
    private val isEnabled: () -> Boolean,
    private val onHapticTick: () -> Unit,
    private val onGestureUpdate: (isBrightness: Boolean, percent: Int) -> Unit
) {
    private enum class EdgeZone { NONE, LEFT, RIGHT }

    private val touchSlop: Int = ViewConfiguration.get(hostView.context).scaledTouchSlop
    private val audioManager: AudioManager? by lazy {
        hostView.context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    private var startRawX: Float = 0f
    private var startRawY: Float = 0f
    private var prevRawY: Float = 0f
    private var armedZone: EdgeZone = EdgeZone.NONE
    private var isDragging: Boolean = false
    private var brightness: Float = -1f
    private var brightnessBucket: Int = -1
    private var audioStep: Int = -1
    private var audioFloat: Float = 0f

    fun reset() {
        armedZone = EdgeZone.NONE
        isDragging = false
    }

    fun dispatchTouchEvent(ev: MotionEvent, superDispatch: (MotionEvent) -> Boolean): Boolean {
        if (!isEnabled()) {
            reset()
            return superDispatch(ev)
        }

        val density = hostView.resources.displayMetrics.density.coerceAtLeast(1f)
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                reset()
                startRawX = ev.rawX
                startRawY = ev.rawY
                prevRawY = ev.rawY
                val width = hostView.width
                val height = hostView.height
                if (ev.pointerCount == 1 && width > 0 && height > 0) {
                    val edgeWidthPx = 76f * density
                    val topGuard = height * 0.10f
                    val bottomGuard = height * 0.90f
                    if (ev.y in topGuard..bottomGuard) {
                        armedZone = when {
                            ev.x <= edgeWidthPx -> EdgeZone.LEFT
                            ev.x >= width - edgeWidthPx -> EdgeZone.RIGHT
                            else -> EdgeZone.NONE
                        }
                        if (armedZone == EdgeZone.LEFT) {
                            val existing = hostView.context.findActivity()?.window?.attributes?.screenBrightness ?: -1f
                            brightness = if (existing >= 0f) existing else 0.5f
                            brightnessBucket = (brightness * 10f).roundToInt()
                        } else if (armedZone == EdgeZone.RIGHT) {
                            audioManager?.let { mgr ->
                                val maxVol = mgr.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                val curVol = mgr.getStreamVolume(AudioManager.STREAM_MUSIC)
                                audioFloat = curVol.toFloat() / maxVol.toFloat()
                                audioStep = curVol
                            }
                        }
                    }
                }
                return superDispatch(ev)
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                reset()
                return superDispatch(ev)
            }

            MotionEvent.ACTION_MOVE -> {
                if (ev.pointerCount > 1) {
                    reset()
                    return superDispatch(ev)
                }
                val dx = ev.rawX - startRawX
                val dy = ev.rawY - startRawY
                val stepDy = ev.rawY - prevRawY
                prevRawY = ev.rawY

                if (armedZone != EdgeZone.NONE) {
                    if (!isDragging) {
                        if (abs(dx) > touchSlop && abs(dx) >= abs(dy)) {
                            armedZone = EdgeZone.NONE
                        } else if (abs(dy) > touchSlop * 1.35f && abs(dy) > abs(dx) * 1.35f) {
                            isDragging = true
                            hostView.cancelLongPress()
                            hostView.parent?.requestDisallowInterceptTouchEvent(true)
                            val cancelEvent = MotionEvent.obtain(ev).apply { action = MotionEvent.ACTION_CANCEL }
                            superDispatch(cancelEvent)
                            cancelEvent.recycle()
                        }
                    }
                    if (isDragging) {
                        val travelHeight = hostView.height.coerceAtLeast(1) * 0.65f
                        val deltaFrac = -stepDy / travelHeight
                        if (armedZone == EdgeZone.LEFT) {
                            brightness = (brightness + deltaFrac).coerceIn(0.02f, 1.0f)
                            hostView.context.findActivity()?.window?.let { win ->
                                val lp: WindowManager.LayoutParams = win.attributes
                                lp.screenBrightness = brightness
                                win.attributes = lp
                            }
                            val pct = (brightness * 100f).roundToInt()
                            val bucket = pct / 10
                            if (bucket != brightnessBucket) {
                                brightnessBucket = bucket
                                onHapticTick()
                            }
                            onGestureUpdate(true, pct)
                        } else if (armedZone == EdgeZone.RIGHT) {
                            audioManager?.let { mgr ->
                                val maxVol = mgr.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                audioFloat = (audioFloat + deltaFrac).coerceIn(0f, 1f)
                                val targetStep = (audioFloat * maxVol).roundToInt().coerceIn(0, maxVol)
                                if (targetStep != audioStep) {
                                    audioStep = targetStep
                                    mgr.setStreamVolume(AudioManager.STREAM_MUSIC, targetStep, 0)
                                    onHapticTick()
                                }
                                val pct = (targetStep * 100f / maxVol).roundToInt()
                                onGestureUpdate(false, pct)
                            }
                        }
                        return true
                    }
                }
                return superDispatch(ev)
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val wasDragging = isDragging
                reset()
                return if (wasDragging) true else superDispatch(ev)
            }
        }
        return superDispatch(ev)
    }
}
