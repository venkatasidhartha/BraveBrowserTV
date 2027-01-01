/* Copyright (c) 2027 The Brave Authors. All rights reserved.
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this file,
 * You can obtain one at https://mozilla.org/MPL/2.0/. */

package org.chromium.chrome.browser.tv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import org.chromium.base.test.BaseRobolectricTestRunner;

import java.util.ArrayList;
import java.util.List;

/** Tests for {@link TvPointerDispatcher}. */
@RunWith(BaseRobolectricTestRunner.class)
public class TvPointerDispatcherTest {
    private final List<String> mReceived = new ArrayList<>();
    private Context mContext;
    private FrameLayout mRoot;

    @Before
    public void setUp() {
        mContext = ApplicationProvider.getApplicationContext();
        mRoot = new FrameLayout(mContext);
        mRoot.layout(0, 0, 1280, 720);
    }

    private View add(FrameLayout parent, String name, boolean handles, int l, int t, int r, int b) {
        View view = new View(mContext);
        view.setOnGenericMotionListener(
                (v, e) -> {
                    mReceived.add(name + ":" + (int) e.getX() + "," + (int) e.getY());
                    return handles;
                });
        parent.addView(view);
        view.layout(l, t, r, b);
        return view;
    }

    private boolean scrollAt(float x, float y) {
        MotionEvent event = MotionEvent.obtain(0, 0, MotionEvent.ACTION_SCROLL, x, y, 0);
        event.setSource(InputDevice.SOURCE_MOUSE);
        boolean isHandled = TvPointerDispatcher.dispatchToViewAt(mRoot, event);
        event.recycle();
        return isHandled;
    }

    @Test
    public void reachesViewsFurtherRightThanTheScreenIsHigh() {
        add(mRoot, "page", true, 0, 75, 1280, 720);
        assertTrue(scrollAt(1200, 600));
        assertEquals(List.of("page:1200,525"), mReceived);
    }

    @Test
    public void usesTheVerticalPosition() {
        add(mRoot, "page", true, 0, 75, 1280, 720);
        add(mRoot, "toolbar", true, 0, 0, 1280, 75);
        assertTrue(scrollAt(50, 600));
        assertEquals(List.of("page:50,525"), mReceived);
    }

    @Test
    public void fallsThroughToTheViewBelow() {
        add(mRoot, "page", true, 0, 0, 1280, 720);
        add(mRoot, "cursor", false, 0, 0, 1280, 720);
        add(mRoot, "hidden", true, 0, 0, 1280, 720).setVisibility(View.GONE);
        assertTrue(scrollAt(10, 20));
        assertEquals(List.of("cursor:10,20", "page:10,20"), mReceived);
    }

    @Test
    public void findsNestedMovedViews() {
        FrameLayout panel = new FrameLayout(mContext);
        mRoot.addView(panel);
        panel.layout(800, 100, 1200, 700);
        panel.setTranslationX(40);
        add(panel, "button", true, 10, 20, 110, 120);
        assertTrue(scrollAt(860, 130));
        assertEquals(List.of("button:10,10"), mReceived);
        assertFalse(scrollAt(805, 130));
    }
}
