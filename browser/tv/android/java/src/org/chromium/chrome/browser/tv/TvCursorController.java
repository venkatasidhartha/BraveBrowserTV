/* Copyright (c) 2027 The Brave Authors. All rights reserved.
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this file,
 * You can obtain one at https://mozilla.org/MPL/2.0/. */

package org.chromium.chrome.browser.tv;

import android.os.SystemClock;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.PointerIcon;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.Window;

import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import org.chromium.build.annotations.NullMarked;

/**
 * Lets a TV remote act as a mouse in a window: arrows move a cursor, OK clicks, holding OK
 * right-clicks, and pushing against an edge scrolls.
 *
 * <p>Events are dispatched as mouse events through the view hierarchy, so web content, the toolbar
 * and native pages all behave as they do with a real mouse. Menus and dialogs have their own
 * windows and keep the standard D-pad focus.
 */
@NullMarked
public class TvCursorController {
    private static final long HIDE_DELAY_MS = 3000;
    private static final long LINK_CHECK_DELAY_MS = 120;
    private static final float MAX_FRAME_S = 0.05f;
    private static final float SCROLL_SPEED_FACTOR = 1.4f;
    // Vertical scrolling starts at the top or bottom edge, but there the toolbar or a bar that the
    // page keeps in place would get the events. They are sent to the middle of the window instead.
    private static final float SCROLL_AREA_TOP = 0.45f;
    private static final float SCROLL_AREA_BOTTOM = 0.6f;

    private final ViewGroup mRoot;
    private final TvCursorMotion mMotion = new TvCursorMotion();
    private final TvCursorView mCursor;
    private final PointerIcon mHandIcon;
    private final float mDensity;
    private final float mVerticalScrollFactor;
    private final float mHorizontalScrollFactor;

    private final Runnable mOnFrame = this::onFrame;
    private final Runnable mHide = this::hide;
    private final Runnable mUpdateLinkState = this::updateLinkState;
    private final Runnable mLongPress = this::onLongPress;

    private boolean mIsShown;
    private boolean mIsAnimating;
    private boolean mIsOkDown;
    private boolean mIsOkConsumed;
    private boolean mIsBackConsumed;
    private long mLastFrameTime;

    public TvCursorController(Window window) {
        mRoot = (ViewGroup) window.getDecorView();
        mDensity = mRoot.getResources().getDisplayMetrics().density;
        mCursor = new TvCursorView(mRoot.getContext());
        mHandIcon = PointerIcon.getSystemIcon(mRoot.getContext(), PointerIcon.TYPE_HAND);
        ViewConfiguration config = ViewConfiguration.get(mRoot.getContext());
        mVerticalScrollFactor = config.getScaledVerticalScrollFactor();
        mHorizontalScrollFactor = config.getScaledHorizontalScrollFactor();
        mRoot.getViewTreeObserver()
                .addOnWindowFocusChangeListener(
                        hasFocus -> {
                            if (!hasFocus) reset();
                        });
    }

    /**
     * Handles a key from the remote. Call from {@link android.app.Activity#dispatchKeyEvent}.
     *
     * @return Whether the event was consumed.
     */
    public boolean onKeyEvent(KeyEvent event) {
        if (event.getKeyCode() == KeyEvent.KEYCODE_BACK) return onBack(event);
        int direction = getDirection(event.getKeyCode());
        boolean isOk = event.getKeyCode() == KeyEvent.KEYCODE_DPAD_CENTER;
        if ((direction == 0 && !isOk) || !event.hasNoModifiers()) return false;
        if (isKeyboardVisible()) {
            reset();
            return false;
        }
        boolean isDown = event.getAction() == KeyEvent.ACTION_DOWN;
        if (isOk) {
            onOk(isDown, event.getRepeatCount());
        } else {
            onArrow(direction, isDown);
        }
        return true;
    }

    /** Lets Back close a tooltip first, instead of leaving the page or the app. */
    private boolean onBack(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            if (event.getRepeatCount() == 0) mIsBackConsumed = TvPopupWindows.closeTopmost(mRoot);
            return mIsBackConsumed;
        }
        boolean isConsumed = mIsBackConsumed;
        mIsBackConsumed = false;
        return isConsumed;
    }

    private static int getDirection(int keyCode) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
                return TvCursorMotion.LEFT;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                return TvCursorMotion.RIGHT;
            case KeyEvent.KEYCODE_DPAD_UP:
                return TvCursorMotion.UP;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                return TvCursorMotion.DOWN;
            default:
                return 0;
        }
    }

    private boolean isKeyboardVisible() {
        WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(mRoot);
        return insets != null && insets.isVisible(WindowInsetsCompat.Type.ime());
    }

    private void onArrow(int direction, boolean isDown) {
        long now = SystemClock.uptimeMillis();
        if (!isDown) {
            mMotion.release(direction, now);
            return;
        }
        show();
        mMotion.press(direction, now);
        onMoved();
        if (mIsAnimating) return;
        mIsAnimating = true;
        mLastFrameTime = now;
        mRoot.postOnAnimation(mOnFrame);
    }

    private void onOk(boolean isDown, int repeatCount) {
        if (isDown) {
            if (repeatCount > 0) return;
            mIsOkDown = true;
            // A click at an invisible cursor would be a surprise, so the first press only shows it.
            mIsOkConsumed = !mIsShown;
            show();
            if (!mIsOkConsumed) {
                mRoot.postDelayed(mLongPress, ViewConfiguration.getLongPressTimeout());
            }
            return;
        }
        mRoot.removeCallbacks(mLongPress);
        if (mIsOkDown && !mIsOkConsumed) click();
        mIsOkDown = false;
    }

    private void onLongPress() {
        mIsOkConsumed = true;
        show();
        long now = SystemClock.uptimeMillis();
        sendMouseEvent(MotionEvent.ACTION_BUTTON_PRESS, MotionEvent.BUTTON_SECONDARY, now);
        sendMouseEvent(MotionEvent.ACTION_BUTTON_RELEASE, MotionEvent.BUTTON_SECONDARY, now);
    }

    /**
     * Sends the same sequence as a real mouse. Native views react to DOWN and UP, web content to
     * the button events. MotionEvent.obtain() can't set the action button, so the release keeps the
     * button state, from which WebMouseEventBuilder then derives it.
     */
    private void click() {
        show();
        if (TvPopupWindows.click(mRoot, mMotion.getX(), mMotion.getY())) return;
        long now = SystemClock.uptimeMillis();
        sendMouseEvent(MotionEvent.ACTION_DOWN, MotionEvent.BUTTON_PRIMARY, now);
        sendMouseEvent(MotionEvent.ACTION_BUTTON_PRESS, MotionEvent.BUTTON_PRIMARY, now);
        sendMouseEvent(MotionEvent.ACTION_BUTTON_RELEASE, MotionEvent.BUTTON_PRIMARY, now);
        sendMouseEvent(MotionEvent.ACTION_UP, /* buttonState= */ 0, now);
    }

    private void onFrame() {
        if (!mIsAnimating) return;
        if (!mMotion.isMoving()) {
            mIsAnimating = false;
            return;
        }
        long now = SystemClock.uptimeMillis();
        float frameSeconds = Math.min(MAX_FRAME_S, (now - mLastFrameTime) / 1000f);
        mLastFrameTime = now;
        int edges = mMotion.step(now, frameSeconds);
        show();
        onMoved();
        if (edges != 0) scroll(edges, mMotion.getSpeed(now) * SCROLL_SPEED_FACTOR * frameSeconds);
        mRoot.postOnAnimation(mOnFrame);
    }

    private void onMoved() {
        mCursor.moveTo(mMotion.getX(), mMotion.getY());
        sendMouseEvent(
                MotionEvent.ACTION_HOVER_MOVE, /* buttonState= */ 0, SystemClock.uptimeMillis());
        mRoot.removeCallbacks(mUpdateLinkState);
        mRoot.postDelayed(mUpdateLinkState, LINK_CHECK_DELAY_MS);
    }

    private void scroll(int edges, float distance) {
        float vertical = distance / mVerticalScrollFactor;
        float horizontal = distance / mHorizontalScrollFactor;
        MotionEvent.PointerCoords coords = new MotionEvent.PointerCoords();
        coords.x = mMotion.getX();
        coords.y = mMotion.getY();
        if ((edges & (TvCursorMotion.UP | TvCursorMotion.DOWN)) != 0) {
            coords.y =
                    Math.max(
                            mRoot.getHeight() * SCROLL_AREA_TOP,
                            Math.min(mRoot.getHeight() * SCROLL_AREA_BOTTOM, coords.y));
        }
        if ((edges & TvCursorMotion.UP) != 0) {
            coords.setAxisValue(MotionEvent.AXIS_VSCROLL, vertical);
        } else if ((edges & TvCursorMotion.DOWN) != 0) {
            coords.setAxisValue(MotionEvent.AXIS_VSCROLL, -vertical);
        }
        if ((edges & TvCursorMotion.LEFT) != 0) {
            coords.setAxisValue(MotionEvent.AXIS_HSCROLL, -horizontal);
        } else if ((edges & TvCursorMotion.RIGHT) != 0) {
            coords.setAxisValue(MotionEvent.AXIS_HSCROLL, horizontal);
        }
        dispatch(
                MotionEvent.ACTION_SCROLL,
                /* buttonState= */ 0,
                SystemClock.uptimeMillis(),
                coords);
    }

    private void sendMouseEvent(int action, int buttonState, long time) {
        MotionEvent.PointerCoords coords = new MotionEvent.PointerCoords();
        coords.x = mMotion.getX();
        coords.y = mMotion.getY();
        coords.pressure = buttonState == 0 ? 0f : 1f;
        dispatch(action, buttonState, time, coords);
    }

    private void dispatch(
            int action, int buttonState, long time, MotionEvent.PointerCoords coords) {
        MotionEvent event = obtainMouseEvent(action, buttonState, time, coords);
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_UP) {
            mRoot.dispatchTouchEvent(event);
        } else if (action == MotionEvent.ACTION_HOVER_MOVE) {
            mRoot.dispatchGenericMotionEvent(event);
        } else {
            TvPointerDispatcher.dispatch(mRoot, event);
        }
        event.recycle();
    }

    private static MotionEvent obtainMouseEvent(
            int action, int buttonState, long time, MotionEvent.PointerCoords coords) {
        MotionEvent.PointerProperties properties = new MotionEvent.PointerProperties();
        properties.id = 0;
        properties.toolType = MotionEvent.TOOL_TYPE_MOUSE;
        return MotionEvent.obtain(
                /* downTime= */ time,
                /* eventTime= */ time,
                action,
                /* pointerCount= */ 1,
                new MotionEvent.PointerProperties[] {properties},
                new MotionEvent.PointerCoords[] {coords},
                /* metaState= */ 0,
                buttonState,
                /* xPrecision= */ 1f,
                /* yPrecision= */ 1f,
                /* deviceId= */ 0,
                /* edgeFlags= */ 0,
                InputDevice.SOURCE_MOUSE,
                /* flags= */ 0);
    }

    /** Asks the view under the cursor which pointer a real mouse would show there. */
    private void updateLinkState() {
        if (!mIsShown) return;
        MotionEvent.PointerCoords coords = new MotionEvent.PointerCoords();
        coords.x = mMotion.getX();
        coords.y = mMotion.getY();
        MotionEvent event =
                obtainMouseEvent(
                        MotionEvent.ACTION_HOVER_MOVE,
                        /* buttonState= */ 0,
                        SystemClock.uptimeMillis(),
                        coords);
        mCursor.setOverLink(mHandIcon.equals(mRoot.onResolvePointerIcon(event, 0)));
        event.recycle();
    }

    private void show() {
        mRoot.removeCallbacks(mHide);
        mRoot.postDelayed(mHide, HIDE_DELAY_MS);
        if (mIsShown) return;
        mIsShown = true;
        mMotion.setBounds(mRoot.getWidth(), mRoot.getHeight(), mDensity);
        mCursor.moveTo(mMotion.getX(), mMotion.getY());
        mRoot.addView(
                mCursor,
                new ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void hide() {
        mRoot.removeCallbacks(mHide);
        mRoot.removeCallbacks(mUpdateLinkState);
        if (!mIsShown) return;
        mIsShown = false;
        mRoot.removeView(mCursor);
    }

    private void reset() {
        mMotion.stop();
        mIsAnimating = false;
        mIsOkDown = false;
        mRoot.removeCallbacks(mOnFrame);
        mRoot.removeCallbacks(mLongPress);
        hide();
    }
}
