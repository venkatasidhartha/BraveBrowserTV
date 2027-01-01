/* Copyright (c) 2027 The Brave Authors. All rights reserved.
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this file,
 * You can obtain one at https://mozilla.org/MPL/2.0/. */

package org.chromium.chrome.browser.tv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

import org.chromium.build.annotations.NullMarked;

/**
 * Draws the cursor: an arrow, plus a dot at the tip while it is over something clickable.
 *
 * <p>This has to be a view that covers the whole window. Web pages are drawn on a SurfaceView below
 * the window, and the system skips the parts of the window where no view draws, so a cursor in a
 * ViewOverlay or in a small view that moves would be invisible there.
 */
@NullMarked
class TvCursorView extends View {
    // Arrow outline on a 36 unit grid, with the tip at the origin.
    private static final float GRID = 36f;
    private static final float[] ARROW = {
        0, 0, 0, 30, 7, 23.5f, 12, 34, 17, 31.7f, 12.3f, 21.5f, 22, 21.5f
    };
    private static final float SIZE_DP = 34f;
    private static final float DOT_RADIUS = 6f;
    private static final int LINK_COLOR = 0xFFFB542B;

    private final Paint mFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mOutline = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mArrow = new Path();
    private final float mUnit;
    private float mTipX;
    private float mTipY;
    private boolean mIsOverLink;

    TvCursorView(Context context) {
        super(context);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        mUnit = SIZE_DP * context.getResources().getDisplayMetrics().density / GRID;
        mOutline.setColor(Color.BLACK);
        mOutline.setStyle(Paint.Style.STROKE);
        mOutline.setStrokeJoin(Paint.Join.ROUND);
        mOutline.setStrokeWidth(2 * mUnit);
        mArrow.moveTo(0, 0);
        for (int i = 2; i < ARROW.length; i += 2) {
            mArrow.lineTo(ARROW[i] * mUnit, ARROW[i + 1] * mUnit);
        }
        mArrow.close();
    }

    /** Puts the tip of the arrow at the given point. */
    void moveTo(float x, float y) {
        mTipX = x;
        mTipY = y;
        invalidate();
    }

    void setOverLink(boolean isOverLink) {
        if (mIsOverLink == isOverLink) return;
        mIsOverLink = isOverLink;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.save();
        canvas.translate(mTipX, mTipY);
        mFill.setColor(Color.WHITE);
        canvas.drawPath(mArrow, mFill);
        canvas.drawPath(mArrow, mOutline);
        if (mIsOverLink) {
            mFill.setColor(LINK_COLOR);
            canvas.drawCircle(0, 0, DOT_RADIUS * mUnit, mFill);
        }
        canvas.restore();
    }
}
