/* Copyright (c) 2027 The Brave Authors. All rights reserved.
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this file,
 * You can obtain one at https://mozilla.org/MPL/2.0/. */

package org.chromium.chrome.browser.tv;

import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inspector.WindowInspector;

import org.chromium.build.annotations.NullMarked;

import java.util.List;

/**
 * Passes clicks to popups such as tooltips. They have their own window above the activity but don't
 * take the key focus, so neither the cursor's events nor the keys of a remote reach them.
 */
@NullMarked
class TvPopupWindows {
    private TvPopupWindows() {}

    /**
     * Clicks the popup at the given position of {@code root}. Popups elsewhere that close on outside
     * touches get one, as they do with a touch screen.
     *
     * @return Whether a popup was clicked, so that the click must not reach the window below.
     */
    static boolean click(ViewGroup root, float x, float y) {
        int[] origin = new int[2];
        root.getLocationOnScreen(origin);
        float screenX = x + origin[0];
        float screenY = y + origin[1];
        List<View> windows = WindowInspector.getGlobalWindowViews();
        for (int i = windows.size() - 1; i >= 0; i--) {
            View popup = windows.get(i);
            if (!isPopup(root, popup)) continue;
            popup.getLocationOnScreen(origin);
            float popupX = screenX - origin[0];
            float popupY = screenY - origin[1];
            if (popupX >= 0
                    && popupY >= 0
                    && popupX < popup.getWidth()
                    && popupY < popup.getHeight()) {
                sendTouch(popup, MotionEvent.ACTION_DOWN, popupX, popupY);
                sendTouch(popup, MotionEvent.ACTION_UP, popupX, popupY);
                return true;
            }
            if (closesOnOutsideTouch(popup)) {
                sendTouch(popup, MotionEvent.ACTION_OUTSIDE, popupX, popupY);
            }
        }
        return false;
    }

    /** Closes the topmost popup that closes on outside touches. Returns whether there was one. */
    static boolean closeTopmost(ViewGroup root) {
        List<View> windows = WindowInspector.getGlobalWindowViews();
        for (int i = windows.size() - 1; i >= 0; i--) {
            View popup = windows.get(i);
            if (!isPopup(root, popup) || !closesOnOutsideTouch(popup)) continue;
            sendTouch(popup, MotionEvent.ACTION_OUTSIDE, -1, -1);
            return true;
        }
        return false;
    }

    private static boolean isPopup(View root, View window) {
        if (window == root || !window.isShown()) return false;
        if (!(window.getLayoutParams() instanceof WindowManager.LayoutParams)) return false;
        WindowManager.LayoutParams params =
                (WindowManager.LayoutParams) window.getLayoutParams();
        return params.type >= WindowManager.LayoutParams.FIRST_SUB_WINDOW
                && params.type <= WindowManager.LayoutParams.LAST_SUB_WINDOW
                && params.token == root.getWindowToken()
                && (params.flags & WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) != 0
                && (params.flags & WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE) == 0;
    }

    private static boolean closesOnOutsideTouch(View popup) {
        WindowManager.LayoutParams params = (WindowManager.LayoutParams) popup.getLayoutParams();
        return (params.flags & WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH) != 0;
    }

    private static void sendTouch(View popup, int action, float x, float y) {
        long now = SystemClock.uptimeMillis();
        MotionEvent event = MotionEvent.obtain(now, now, action, x, y, /* metaState= */ 0);
        popup.dispatchTouchEvent(event);
        event.recycle();
    }
}
