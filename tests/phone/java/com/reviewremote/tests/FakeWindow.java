package com.reviewremote.tests;

import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadows.ShadowAccessibilityWindowInfo;

/** Robolectric's window gives a copy of what is in it, and a copy can't be pressed. This one gives the thing itself. */
@Implements(AccessibilityWindowInfo.class)
public class FakeWindow extends ShadowAccessibilityWindowInfo {
    static FakeAnkiScreen screen;

    @Override
    @Implementation
    protected AccessibilityNodeInfo getRoot() {
        return screen.getRootInActiveWindow();
    }
}
