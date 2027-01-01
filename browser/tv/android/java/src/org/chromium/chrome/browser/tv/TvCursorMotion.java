/* Copyright (c) 2027 The Brave Authors. All rights reserved.
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this file,
 * You can obtain one at https://mozilla.org/MPL/2.0/. */

package org.chromium.chrome.browser.tv;

import androidx.annotation.VisibleForTesting;

import org.chromium.build.annotations.NullMarked;

/** Position and acceleration of the TV cursor. Distances are in pixels, times in milliseconds. */
@NullMarked
class TvCursorMotion {
    static final int LEFT = 1;
    static final int RIGHT = 1 << 1;
    static final int UP = 1 << 2;
    static final int DOWN = 1 << 3;

    @VisibleForTesting static final float TAP_DP = 9f;
    @VisibleForTesting static final float MIN_SPEED_DP_PER_S = 110f;
    @VisibleForTesting static final float MAX_SPEED_DP_PER_S = 700f;
    // Keeps the arrow, which hangs to the lower right of its tip, visible at those edges.
    @VisibleForTesting static final float EDGE_DP = 12f;
    private static final float RAMP_S = 0.9f;
    private static final float DIAGONAL_FACTOR = 0.7071f;
    private static final long GLIDE_DELAY_MS = 180;
    // Some remotes send quick release/press pairs while a key is held. Treat those as one hold.
    private static final long REJOIN_MS = 120;

    private float mX;
    private float mY;
    private float mMaxX;
    private float mMaxY;
    private float mDensity = 1f;
    private int mDirections;
    private int mLastReleased;
    private long mPressedAt;
    private long mReleasedAt;

    /** Sets the area the cursor can move in. The first call puts the cursor in the centre. */
    void setBounds(float width, float height, float density) {
        boolean isFirst = mMaxX == 0;
        mMaxX = Math.max(0, width - EDGE_DP * density);
        mMaxY = Math.max(0, height - EDGE_DP * density);
        mDensity = density;
        if (isFirst) {
            mX = width / 2;
            mY = height / 2;
        }
        clamp();
    }

    float getX() {
        return mX;
    }

    float getY() {
        return mY;
    }

    boolean isMoving() {
        return mDirections != 0;
    }

    void press(int direction, long now) {
        if ((mDirections & direction) != 0) return;
        boolean wasGliding = mReleasedAt - mPressedAt >= GLIDE_DELAY_MS;
        boolean isRejoin =
                mDirections == 0
                        && wasGliding
                        && mLastReleased == direction
                        && now - mReleasedAt < REJOIN_MS;
        if (mDirections == 0 && !isRejoin) mPressedAt = now;
        mDirections |= direction;
        if (!isRejoin) move(direction, TAP_DP * mDensity);
    }

    void release(int direction, long now) {
        if ((mDirections & direction) == 0) return;
        mDirections &= ~direction;
        if (mDirections == 0) {
            mReleasedAt = now;
            mLastReleased = direction;
        }
    }

    void stop() {
        mDirections = 0;
        mLastReleased = 0;
    }

    /** Moves the cursor by one frame and returns the edges it is being pushed against. */
    int step(long now, float frameSeconds) {
        float distance = getSpeed(now) * frameSeconds;
        return distance == 0 ? 0 : move(mDirections, distance);
    }

    /** Returns the current speed in pixels per second, or 0 if the cursor is not gliding. */
    float getSpeed(long now) {
        long glidedMs = now - mPressedAt - GLIDE_DELAY_MS;
        if (mDirections == 0 || glidedMs < 0) return 0;
        float ramp = Math.min(1f, glidedMs / 1000f / RAMP_S);
        float speedDp =
                MIN_SPEED_DP_PER_S + (MAX_SPEED_DP_PER_S - MIN_SPEED_DP_PER_S) * ramp * ramp;
        return speedDp * mDensity;
    }

    private int move(int directions, float distance) {
        boolean isHorizontal = (directions & (LEFT | RIGHT)) != 0;
        boolean isVertical = (directions & (UP | DOWN)) != 0;
        if (isHorizontal && isVertical) distance *= DIAGONAL_FACTOR;
        if ((directions & LEFT) != 0) mX -= distance;
        if ((directions & RIGHT) != 0) mX += distance;
        if ((directions & UP) != 0) mY -= distance;
        if ((directions & DOWN) != 0) mY += distance;

        int edges = 0;
        if (mX <= 0) edges |= LEFT;
        if (mX >= mMaxX) edges |= RIGHT;
        if (mY <= 0) edges |= UP;
        if (mY >= mMaxY) edges |= DOWN;
        clamp();
        return edges & directions;
    }

    private void clamp() {
        mX = Math.max(0, Math.min(mMaxX, mX));
        mY = Math.max(0, Math.min(mMaxY, mY));
    }
}
