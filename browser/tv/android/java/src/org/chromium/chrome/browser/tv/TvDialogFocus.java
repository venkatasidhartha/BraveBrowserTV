/* Copyright (c) 2027 The Brave Authors. All rights reserved.
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this file,
 * You can obtain one at https://mozilla.org/MPL/2.0/. */

package org.chromium.chrome.browser.tv;

import android.view.View;

import androidx.activity.ComponentDialog;

import org.chromium.build.annotations.NullMarked;
import org.chromium.build.annotations.Nullable;
import org.chromium.ui.modaldialog.ModalDialogManager.ModalDialogManagerObserver;
import org.chromium.ui.modaldialog.ModalDialogProperties;
import org.chromium.ui.modelutil.PropertyModel;

/**
 * Selects a button when a dialog opens. Otherwise the focus is on the dialog itself and the OK key
 * of a remote does nothing until an arrow is pressed.
 */
@NullMarked
public class TvDialogFocus implements ModalDialogManagerObserver {
    private boolean mIsProtected;

    @Override
    public void onDialogCreated(PropertyModel model, @Nullable ComponentDialog dialog) {
        // Dialogs that guard against accidental taps, such as permission requests.
        mIsProtected = model.get(ModalDialogProperties.BUTTON_TAP_PROTECTION_PERIOD_MS) > 0;
    }

    @Override
    public void onDialogShown(View dialogView) {
        boolean isProtected = mIsProtected;
        dialogView.post(() -> focusButton(dialogView, isProtected));
    }

    private static void focusButton(View dialogView, boolean isProtected) {
        View focused = dialogView.findFocus();
        // Keep the focus of dialogs that choose it themselves, such as on a text field.
        if (focused != null && focused != dialogView) return;
        if (isProtected) {
            if (!focus(dialogView, R.id.negative_button)) focus(dialogView, R.id.positive_button);
        } else {
            if (!focus(dialogView, R.id.positive_button)) focus(dialogView, R.id.negative_button);
        }
    }

    private static boolean focus(View dialogView, int id) {
        View button = dialogView.findViewById(id);
        return button != null && button.isShown() && button.requestFocusFromTouch();
    }
}
