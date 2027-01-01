/* Copyright (c) 2027 The Brave Authors. All rights reserved.
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this file,
 * You can obtain one at https://mozilla.org/MPL/2.0/. */

package org.chromium.chrome.browser.tv;

import android.graphics.Matrix;
import android.os.Build;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.VisibleForTesting;

import org.chromium.build.annotations.NullMarked;

import java.util.Arrays;

/** Sends mouse button and scroll events to the view under the cursor. */
@NullMarked
class TvPointerDispatcher {
    private TvPointerDispatcher() {}

    /**
     * Dispatches a button or scroll event to {@code root}.
     *
     * <p>In Android 14, ViewGroup#dispatchGenericPointerEvent compares the x coordinate of the event
     * with both the horizontal and the vertical bounds of each child. On a landscape screen all
     * clicks and scrolls that are further right than the screen is high are lost, and others can
     * reach the wrong view. Hover and touch events are not affected.
     */
    static boolean dispatch(ViewGroup root, MotionEvent event) {
        if (Build.VERSION.SDK_INT != Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return root.dispatchGenericMotionEvent(event);
        }
        return dispatchToViewAt(root, event);
    }

    /** Does what the framework should do: offers the event to the topmost view first. */
    @VisibleForTesting
    static boolean dispatchToViewAt(View view, MotionEvent event) {
        if (!(view instanceof ViewGroup) || ((ViewGroup) view).getChildCount() == 0) {
            return view.dispatchGenericMotionEvent(event);
        }
        ViewGroup group = (ViewGroup) view;
        for (View child : getChildrenFromTop(group)) {
            if (child.getVisibility() != View.VISIBLE) continue;
            MotionEvent childEvent = MotionEvent.obtain(event);
            childEvent.offsetLocation(
                    group.getScrollX() - child.getLeft(), group.getScrollY() - child.getTop());
            Matrix inverse = new Matrix();
            if (!child.getMatrix().isIdentity() && child.getMatrix().invert(inverse)) {
                childEvent.transform(inverse);
            }
            boolean isInside =
                    childEvent.getX() >= 0
                            && childEvent.getX() < child.getWidth()
                            && childEvent.getY() >= 0
                            && childEvent.getY() < child.getHeight();
            boolean isHandled = isInside && dispatchToViewAt(child, childEvent);
            childEvent.recycle();
            if (isHandled) return true;
        }
        // Not ViewGroup#dispatchGenericMotionEvent, which would look for a child again.
        if (group.onGenericMotionEvent(event)) return true;
        return event.getActionMasked() == MotionEvent.ACTION_BUTTON_PRESS
                && event.getButtonState() == MotionEvent.BUTTON_SECONDARY
                && group.isContextClickable()
                && group.performContextClick(event.getX(), event.getY());
    }

    private static View[] getChildrenFromTop(ViewGroup group) {
        int count = group.getChildCount();
        View[] children = new View[count];
        for (int i = 0; i < count; i++) children[i] = group.getChildAt(count - 1 - i);
        // The sort is stable, so children with the same elevation stay in reverse drawing order.
        Arrays.sort(children, (a, b) -> Float.compare(b.getZ(), a.getZ()));
        return children;
    }
}
