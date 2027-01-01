/* Copyright (c) 2027 The Brave Authors. All rights reserved.
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this file,
 * You can obtain one at https://mozilla.org/MPL/2.0/. */

package org.chromium.chrome.browser.tv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import org.chromium.base.test.BaseRobolectricTestRunner;

/** Tests for {@link TvCursorMotion}. */
@RunWith(BaseRobolectricTestRunner.class)
public class TvCursorMotionTest {
    private static final float DELTA = 0.01f;
    private static final float FRAME_S = 0.016f;
    private static final int WIDTH = 1280;
    private static final int HEIGHT = 720;

    private TvCursorMotion mMotion;

    @Before
    public void setUp() {
        mMotion = new TvCursorMotion();
        mMotion.setBounds(WIDTH, HEIGHT, /* density= */ 1f);
    }

    private int runFrames(long from, long durationMs) {
        int edges = 0;
        for (long t = from; t < from + durationMs; t += 16) edges |= mMotion.step(t, FRAME_S);
        return edges;
    }

    @Test
    public void startsCentred() {
        assertEquals(WIDTH / 2f, mMotion.getX(), DELTA);
        assertEquals(HEIGHT / 2f, mMotion.getY(), DELTA);
    }

    @Test
    public void shortPressMovesOneStep() {
        mMotion.press(TvCursorMotion.RIGHT, 0);
        assertEquals(0, mMotion.step(100, FRAME_S));
        mMotion.release(TvCursorMotion.RIGHT, 100);
        runFrames(200, 500);
        assertEquals(WIDTH / 2f + TvCursorMotion.TAP_DP, mMotion.getX(), DELTA);
        assertFalse(mMotion.isMoving());
    }

    @Test
    public void keyRepeatDoesNotAddSteps() {
        mMotion.press(TvCursorMotion.RIGHT, 0);
        mMotion.press(TvCursorMotion.RIGHT, 50);
        assertEquals(WIDTH / 2f + TvCursorMotion.TAP_DP, mMotion.getX(), DELTA);
    }

    @Test
    public void stopsAtEachEdgeAndReportsIt() {
        int[] directions = {
            TvCursorMotion.LEFT, TvCursorMotion.RIGHT, TvCursorMotion.UP, TvCursorMotion.DOWN
        };
        for (int direction : directions) {
            setUp();
            mMotion.press(direction, 0);
            assertEquals(direction, runFrames(0, 4000));
            assertTrue(mMotion.getX() >= 0 && mMotion.getX() <= WIDTH - TvCursorMotion.EDGE_DP);
            assertTrue(mMotion.getY() >= 0 && mMotion.getY() <= HEIGHT - TvCursorMotion.EDGE_DP);
        }
    }

    @Test
    public void slidingAlongAnEdgeDoesNotReportIt() {
        mMotion.press(TvCursorMotion.DOWN, 0);
        runFrames(0, 4000);
        mMotion.release(TvCursorMotion.DOWN, 4000);
        mMotion.press(TvCursorMotion.LEFT, 5000);
        assertEquals(0, mMotion.step(5300, FRAME_S));
    }

    @Test
    public void diagonalMovesEquallyOnBothAxes() {
        mMotion.press(TvCursorMotion.RIGHT, 0);
        mMotion.press(TvCursorMotion.DOWN, 0);
        float x = mMotion.getX();
        float y = mMotion.getY();
        mMotion.step(1000, FRAME_S);
        assertTrue(mMotion.getX() > x);
        assertEquals(mMotion.getX() - x, mMotion.getY() - y, DELTA);
    }

    @Test
    public void speedRampsUpToTheMaximum() {
        mMotion.press(TvCursorMotion.RIGHT, 0);
        assertEquals(0, mMotion.getSpeed(100), DELTA);
        assertEquals(TvCursorMotion.MIN_SPEED_DP_PER_S, mMotion.getSpeed(180), DELTA);
        assertEquals(TvCursorMotion.MAX_SPEED_DP_PER_S, mMotion.getSpeed(60000), DELTA);
    }

    @Test
    public void quickReleaseAndPressKeepsTheSpeed() {
        mMotion.press(TvCursorMotion.RIGHT, 0);
        mMotion.release(TvCursorMotion.RIGHT, 2000);
        float x = mMotion.getX();
        mMotion.press(TvCursorMotion.RIGHT, 2040);
        assertEquals(x, mMotion.getX(), DELTA);
        assertEquals(TvCursorMotion.MAX_SPEED_DP_PER_S, mMotion.getSpeed(2056), DELTA);
    }

    @Test
    public void rapidShortPressesEachMoveOneStep() {
        for (int i = 0; i < 5; i++) {
            mMotion.press(TvCursorMotion.RIGHT, i * 80);
            mMotion.release(TvCursorMotion.RIGHT, i * 80 + 40);
        }
        assertEquals(WIDTH / 2f + 5 * TvCursorMotion.TAP_DP, mMotion.getX(), DELTA);
    }

    @Test
    public void laterPressIsANewStep() {
        mMotion.press(TvCursorMotion.RIGHT, 0);
        mMotion.release(TvCursorMotion.RIGHT, 50);
        float x = mMotion.getX();
        mMotion.press(TvCursorMotion.RIGHT, 500);
        assertEquals(x + TvCursorMotion.TAP_DP, mMotion.getX(), DELTA);
        assertEquals(0, mMotion.getSpeed(560), DELTA);
    }
}
