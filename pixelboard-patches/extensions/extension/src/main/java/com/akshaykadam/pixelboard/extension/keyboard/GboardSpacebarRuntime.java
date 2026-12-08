package com.akshaykadam.pixelboard.extension.keyboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import com.akshaykadam.pixelboard.extension.settings.GboardPatchesSettings;

/**
 * Runtime settings and Push-to-Talk state machine for PixelBoard spacebar enhancements:
 * 1) 2-choose-1 selector between Gboard's native 1D spacebar cursor swipe (ScrubMove)
 *    and Gboard's 2D Trackpad (Free Cursor).
 * 2) Hold-Spacebar Push-to-Talk voice recognition (same entry as top-right mic button,
 *    hold to speak and release to stop).
 */
public final class GboardSpacebarRuntime {
    private static final String TAG = "GboardPatches";

    public static final int KEYCODE_SPACE = 62;
    public static final String FLAG_FREE_CURSOR = "free_cursor";
    public static final String FLAG_FREE_CURSOR_LOCK_MODE = "free_cursor_lock_mode";

    public static final String SCRUB_MOVE_HANDLER_CLASS =
            "com.google.android.libraries.inputmethod.motioneventhandler.scrubmove.ScrubMoveMotionEventHandler";
    public static final String SCRUB_MOVE_HANDLER_SHORT =
            ".motioneventhandler.scrubmove.ScrubMoveMotionEventHandler";
    public static final String FREE_CURSOR_HANDLER_CLASS =
            "com.google.android.libraries.inputmethod.freecursor.TriggerFreeCursorMotionEventHandler";
    public static final String FREE_CURSOR_HANDLER_SHORT =
            ".freecursor.TriggerFreeCursorMotionEventHandler";
    public static final String PREF_KEY_ENABLE_SCRUB_MOVE = "enable_scrub_move";

    public static final String PREF_SPACEBAR_CURSOR_MODE = "pixelboard_spacebar_cursor_mode";
    public static final String MODE_SCRUB = "scrub";
    public static final String MODE_TRACKPAD = "trackpad";
    public static final boolean DEFAULT_TRACKPAD_MODE = false;

    public static final String PREF_HOLD_SPACE_VOICE_PTT = "pixelboard_hold_space_voice_ptt";
    public static final boolean DEFAULT_HOLD_SPACE_VOICE_PTT = true;

    public static final long LONG_PRESS_TIMEOUT_MS = 320L;
    public static final long SPURIOUS_CANCEL_GUARD_MS = 250L;

    private static volatile Context cachedAppContext;
    private static volatile Boolean cachedTrackpadMode;
    private static volatile Boolean cachedHoldSpaceVoiceEnabled;

    private GboardSpacebarRuntime() {
    }

    public static void seedContext(Context context) {
        if (context == null) {
            return;
        }
        Context app = context.getApplicationContext();
        cachedAppContext = app != null ? app : context;
    }

    private static Context resolveContext(Context context) {
        if (context != null) {
            seedContext(context);
            return cachedAppContext;
        }
        return cachedAppContext;
    }

    public static boolean isTrackpadMode(Context context) {
        Context resolved = resolveContext(context);
        if (resolved != null) {
            try {
                SharedPreferences prefs = GboardPatchesSettings.preferences(resolved);
                String mode = prefs.getString(PREF_SPACEBAR_CURSOR_MODE, null);
                boolean trackpad;
                if (MODE_TRACKPAD.equals(mode)) {
                    trackpad = true;
                } else if (MODE_SCRUB.equals(mode)) {
                    trackpad = false;
                } else {
                    trackpad = DEFAULT_TRACKPAD_MODE;
                }
                cachedTrackpadMode = Boolean.valueOf(trackpad);
                return trackpad;
            } catch (Throwable t) {
                Log.w(TAG, "[spacebar] failed reading cursor mode", t);
            }
        }
        Boolean cached = cachedTrackpadMode;
        return cached != null ? cached.booleanValue() : DEFAULT_TRACKPAD_MODE;
    }

    public static void setTrackpadMode(Context context, boolean trackpad) {
        cachedTrackpadMode = Boolean.valueOf(trackpad);
        Context resolved = resolveContext(context);
        if (resolved != null) {
            try {
                GboardPatchesSettings.preferences(resolved)
                        .edit()
                        .putString(PREF_SPACEBAR_CURSOR_MODE, trackpad ? MODE_TRACKPAD : MODE_SCRUB)
                        .commit();
            } catch (Throwable t) {
                Log.w(TAG, "[spacebar] failed saving cursor mode", t);
            }
        }
    }

    public static boolean isHoldSpaceVoiceEnabled(Context context) {
        Context resolved = resolveContext(context);
        if (resolved != null) {
            try {
                SharedPreferences prefs = GboardPatchesSettings.preferences(resolved);
                boolean enabled = prefs.getBoolean(
                        PREF_HOLD_SPACE_VOICE_PTT, DEFAULT_HOLD_SPACE_VOICE_PTT);
                cachedHoldSpaceVoiceEnabled = Boolean.valueOf(enabled);
                return enabled;
            } catch (Throwable t) {
                Log.w(TAG, "[spacebar] failed reading hold-space voice setting", t);
            }
        }
        Boolean cached = cachedHoldSpaceVoiceEnabled;
        return cached != null ? cached.booleanValue() : DEFAULT_HOLD_SPACE_VOICE_PTT;
    }

    public static void setHoldSpaceVoiceEnabled(Context context, boolean enabled) {
        cachedHoldSpaceVoiceEnabled = Boolean.valueOf(enabled);
        Context resolved = resolveContext(context);
        if (resolved != null) {
            try {
                GboardPatchesSettings.preferences(resolved)
                        .edit()
                        .putBoolean(PREF_HOLD_SPACE_VOICE_PTT, enabled)
                        .commit();
            } catch (Throwable t) {
                Log.w(TAG, "[spacebar] failed saving hold-space voice setting", t);
            }
        }
    }

    /**
     * Hooked from GboardAiWritingToolsRuntime.applyOverriddenFlagValue().
     * Returns Boolean.TRUE (Trackpad) or Boolean.FALSE (Native ScrubMove) for
     * free_cursor / free_cursor_lock_mode; returns null for all other flags.
     */
    public static Boolean overrideFreeCursorFlag(
            Context context, String flagName, Object originalResult) {
        if (flagName == null || !(originalResult instanceof Boolean)) {
            return null;
        }
        if (FLAG_FREE_CURSOR.equals(flagName) || FLAG_FREE_CURSOR_LOCK_MODE.equals(flagName)) {
            return Boolean.valueOf(isTrackpadMode(context));
        }
        return null;
    }

    public static boolean isFreeCursorHandlerName(String className) {
        if (className == null) {
            return false;
        }
        return FREE_CURSOR_HANDLER_CLASS.equals(className)
                || FREE_CURSOR_HANDLER_SHORT.equals(className)
                || className.endsWith(".TriggerFreeCursorMotionEventHandler");
    }

    public static boolean isScrubMoveHandlerName(String className) {
        if (className == null) {
            return false;
        }
        return SCRUB_MOVE_HANDLER_CLASS.equals(className)
                || SCRUB_MOVE_HANDLER_SHORT.equals(className)
                || className.endsWith(".ScrubMoveMotionEventHandler");
    }

    /**
     * Pure JVM-testable state machine for Hold-Spacebar Push-to-Talk voice recognition.
     */
    public static final class SpacebarPttStateMachine {
        public static final int ACTION_NONE = 0;
        public static final int ACTION_SCHEDULE_TIMER = 1;
        public static final int ACTION_CANCEL_TIMER = 2;
        public static final int ACTION_START_VOICE = 3;
        public static final int ACTION_SWALLOW = 4;
        public static final int ACTION_STOP_VOICE_AND_SWALLOW = 5;

        private boolean tracking;
        private boolean pttActive;
        private int pointerId = -1;
        private float downX;
        private float downY;
        private long pttStartedAtMs;

        public boolean isTracking() {
            return tracking;
        }

        public boolean isPttActive() {
            return pttActive;
        }

        public int getPointerId() {
            return pointerId;
        }

        public int onDown(int pointerId, float x, float y, boolean isSpacebar, boolean enabled) {
            if (!enabled || !isSpacebar) {
                if (tracking || pttActive) {
                    reset();
                    return ACTION_CANCEL_TIMER;
                }
                return ACTION_NONE;
            }
            this.tracking = true;
            this.pttActive = false;
            this.pointerId = pointerId;
            this.downX = x;
            this.downY = y;
            this.pttStartedAtMs = 0L;
            return ACTION_SCHEDULE_TIMER;
        }

        public int onPointerDown() {
            if (pttActive) {
                return ACTION_SWALLOW;
            }
            if (tracking) {
                reset();
                return ACTION_CANCEL_TIMER;
            }
            return ACTION_NONE;
        }

        public int onMove(float x, float y, float slopPx) {
            if (pttActive) {
                return ACTION_SWALLOW;
            }
            if (!tracking) {
                return ACTION_NONE;
            }
            float dx = x - downX;
            float dy = y - downY;
            if ((dx * dx) + (dy * dy) > (slopPx * slopPx)) {
                reset();
                return ACTION_CANCEL_TIMER;
            }
            return ACTION_NONE;
        }

        public int onLongPressTimeout(long nowMs) {
            if (!tracking || pttActive) {
                return ACTION_NONE;
            }
            pttActive = true;
            pttStartedAtMs = nowMs;
            return ACTION_START_VOICE;
        }

        public int onUp(int releasedPointerId, boolean isPrimaryUp) {
            if (pttActive) {
                if (isPrimaryUp || releasedPointerId == pointerId) {
                    reset();
                    return ACTION_STOP_VOICE_AND_SWALLOW;
                }
                return ACTION_SWALLOW;
            }
            if (tracking && (isPrimaryUp || releasedPointerId == pointerId)) {
                reset();
                return ACTION_CANCEL_TIMER;
            }
            return ACTION_NONE;
        }

        public int onCancel(long nowMs) {
            if (pttActive) {
                long elapsed = nowMs - pttStartedAtMs;
                reset();
                if (elapsed >= SPURIOUS_CANCEL_GUARD_MS) {
                    return ACTION_STOP_VOICE_AND_SWALLOW;
                }
                return ACTION_CANCEL_TIMER;
            }
            if (tracking) {
                reset();
                return ACTION_CANCEL_TIMER;
            }
            return ACTION_NONE;
        }

        public int onDeactivate() {
            if (tracking || pttActive) {
                reset();
                return ACTION_CANCEL_TIMER;
            }
            return ACTION_NONE;
        }

        public void reset() {
            tracking = false;
            pttActive = false;
            pointerId = -1;
            downX = 0f;
            downY = 0f;
            pttStartedAtMs = 0L;
        }
    }
}
