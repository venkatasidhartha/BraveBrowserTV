/* Copyright (c) 2027 The Brave Authors. All rights reserved.
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this file,
 * You can obtain one at https://mozilla.org/MPL/2.0/. */

package org.chromium.chrome.browser.tv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.PopupWindow;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.shadows.ShadowLooper;

import org.chromium.base.test.BaseRobolectricTestRunner;

/** Tests for {@link TvPopupWindows}. */
@RunWith(BaseRobolectricTestRunner.class)
public class TvPopupWindowsTest {
    private static final int SIZE = 100;

    private Activity mActivity;
    private ViewGroup mRoot;
    private int mClicks;

    @Before
    public void setUp() {
        mActivity = Robolectric.buildActivity(Activity.class).setup().get();
        mRoot = (ViewGroup) mActivity.getWindow().getDecorView();
    }

    private PopupWindow showPopup(boolean isFocusable, boolean isOutsideTouchable) {
        View content = new View(mActivity);
        content.setOnClickListener(v -> mClicks++);
        PopupWindow popup = new PopupWindow(content, SIZE, SIZE, isFocusable);
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popup.setOutsideTouchable(isOutsideTouchable);
        popup.showAtLocation(mRoot, Gravity.TOP | Gravity.LEFT, 0, 0);
        ShadowLooper.idleMainLooper();
        return popup;
    }

    private boolean click(float x, float y) {
        boolean isHandled = TvPopupWindows.click(mRoot, x, y);
        ShadowLooper.idleMainLooper();
        return isHandled;
    }

    @Test
    public void clicksThePopupUnderTheCursor() {
        PopupWindow popup = showPopup(/* isFocusable= */ false, /* isOutsideTouchable= */ true);
        assertTrue(click(SIZE / 2, SIZE / 2));
        assertEquals(1, mClicks);
        assertTrue(popup.isShowing());
    }

    @Test
    public void clickElsewhereClosesThePopupAndReachesThePage() {
        PopupWindow popup = showPopup(/* isFocusable= */ false, /* isOutsideTouchable= */ true);
        assertFalse(click(SIZE * 2, SIZE * 2));
        assertEquals(0, mClicks);
        assertFalse(popup.isShowing());
    }

    @Test
    public void clickElsewhereKeepsPopupsThatIgnoreOutsideTouches() {
        PopupWindow popup = showPopup(/* isFocusable= */ false, /* isOutsideTouchable= */ false);
        assertFalse(click(SIZE * 2, SIZE * 2));
        assertFalse(TvPopupWindows.closeTopmost(mRoot));
        assertTrue(popup.isShowing());
    }

    @Test
    public void backClosesThePopupOnce() {
        PopupWindow popup = showPopup(/* isFocusable= */ false, /* isOutsideTouchable= */ true);
        assertTrue(TvPopupWindows.closeTopmost(mRoot));
        ShadowLooper.idleMainLooper();
        assertFalse(popup.isShowing());
        assertFalse(TvPopupWindows.closeTopmost(mRoot));
    }

    @Test
    public void ignoresPopupsThatTakeTheKeys() {
        showPopup(/* isFocusable= */ true, /* isOutsideTouchable= */ true);
        assertFalse(click(SIZE / 2, SIZE / 2));
        assertFalse(TvPopupWindows.closeTopmost(mRoot));
        assertEquals(0, mClicks);
    }
}
