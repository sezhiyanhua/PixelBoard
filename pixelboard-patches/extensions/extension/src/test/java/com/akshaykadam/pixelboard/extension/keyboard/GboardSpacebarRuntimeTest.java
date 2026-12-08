package com.akshaykadam.pixelboard.extension.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class GboardSpacebarRuntimeTest {
    @Test
    public void overrideFreeCursorFlagFollowsSelectedMode() {
        GboardSpacebarRuntime.setTrackpadMode(null, false);
        assertEquals(
                Boolean.FALSE,
                GboardSpacebarRuntime.overrideFreeCursorFlag(null, "free_cursor", Boolean.TRUE));
        assertEquals(
                Boolean.FALSE,
                GboardSpacebarRuntime.overrideFreeCursorFlag(
                        null, "free_cursor_lock_mode", Boolean.TRUE));
        assertNull(GboardSpacebarRuntime.overrideFreeCursorFlag(null, "other_flag", Boolean.FALSE));

        GboardSpacebarRuntime.setTrackpadMode(null, true);
        assertEquals(
                Boolean.TRUE,
                GboardSpacebarRuntime.overrideFreeCursorFlag(null, "free_cursor", Boolean.FALSE));
        assertEquals(
                Boolean.TRUE,
                GboardSpacebarRuntime.overrideFreeCursorFlag(
                        null, "free_cursor_lock_mode", Boolean.FALSE));

        GboardSpacebarRuntime.setTrackpadMode(null, false);
    }

    @Test
    public void holdSpacebarPttLifecycleAndSwipeCancellation() {
        GboardSpacebarRuntime.SpacebarPttStateMachine sm =
                new GboardSpacebarRuntime.SpacebarPttStateMachine();

        // Short tap passes through cleanly
        assertEquals(
                GboardSpacebarRuntime.SpacebarPttStateMachine.ACTION_SCHEDULE_TIMER,
                sm.onDown(0, 500f, 100f, true, true));
        assertEquals(
                GboardSpacebarRuntime.SpacebarPttStateMachine.ACTION_CANCEL_TIMER,
                sm.onUp(0, true));
        assertFalse(sm.isTracking());
        assertFalse(sm.isPttActive());

        // Horizontal swipe cancels PTT immediately so cursor swipe works seamlessly
        assertEquals(
                GboardSpacebarRuntime.SpacebarPttStateMachine.ACTION_SCHEDULE_TIMER,
                sm.onDown(1, 500f, 100f, true, true));
        assertEquals(
                GboardSpacebarRuntime.SpacebarPttStateMachine.ACTION_CANCEL_TIMER,
                sm.onMove(550f, 100f, 36f));
        assertEquals(
                GboardSpacebarRuntime.SpacebarPttStateMachine.ACTION_NONE,
                sm.onLongPressTimeout(1000L));

        // Hold still -> launch voice -> release -> stop voice and swallow space
        assertEquals(
                GboardSpacebarRuntime.SpacebarPttStateMachine.ACTION_SCHEDULE_TIMER,
                sm.onDown(2, 500f, 100f, true, true));
        assertEquals(
                GboardSpacebarRuntime.SpacebarPttStateMachine.ACTION_START_VOICE,
                sm.onLongPressTimeout(2000L));
        assertTrue(sm.isPttActive());
        assertEquals(
                GboardSpacebarRuntime.SpacebarPttStateMachine.ACTION_SWALLOW,
                sm.onMove(600f, 120f, 36f));
        assertEquals(
                GboardSpacebarRuntime.SpacebarPttStateMachine.ACTION_STOP_VOICE_AND_SWALLOW,
                sm.onUp(2, true));
        assertFalse(sm.isPttActive());
    }
}
