package com.gathin.tvhome;

import android.accessibilityservice.AccessibilityService;
import android.content.res.Resources;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.List;
import java.util.Locale;

/** Optional focus correction for the stock Android TV pairing prompt. Navigation only.
 * Only examine action_title buttons. Never inspect instructions, PIN, device name or input.
 * No clicks, embedded gestures, synthesized keys, writes or automatic confirmation. */
@SuppressWarnings("deprecation")
public final class GoPairingFocus extends AccessibilityService {
    private static final String SETTINGS = "com.android.tv.settings";
    private static final String PROMPT = SETTINGS + ".accessories.BluetoothPairingDialog";
    private static final String TITLE = SETTINGS + ":id/action_title";
    private static final String TAG = "TVHome-Focus";
    private static GoPairingFocus active;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable attempt = this::focus;
    private int window = -1;
    private int tries;

    @Override protected void onServiceConnected() { active = this; }

    // A user operating the D-pad always takes precedence over a pending focus request.
    static void userNavigated() {
        if (active != null && active.tries > 0) active.cancel();
    }

    private void cancel() {
        handler.removeCallbacks(attempt);
        tries = 0;
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                || !SETTINGS.contentEquals(event.getPackageName() == null ? "" : event.getPackageName())) return;
        int id = event.getWindowId();
        if (id < 0 || event.getClassName() == null || !PROMPT.contentEquals(event.getClassName())) {
            cancel();
            window = -1;
            return;
        }
        if (id == window) return;
        cancel();
        window = id;
        tries = 4;
        handler.postDelayed(attempt, 130);
    }

    private String resource(String key) {
        try {
            Resources res = getPackageManager().getResourcesForApplication(SETTINGS);
            int id = res.getIdentifier(key, "string", SETTINGS);
            if (id != 0) return normalize(res.getString(id));
        } catch (Exception unavailable) { /* Locale-specific labels below. */ }
        return "";
    }

    private static String normalize(CharSequence text) {
        return text == null ? "" : text.toString().trim().toLowerCase(Locale.ROOT);
    }

    static boolean positive(String value, String local) {
        return !value.isEmpty() && (value.equals(local) || value.equals("vincular")
                || value.equals("sincronizar") || value.equals("vincular dispositivo")
                || value.equals("emparejar") || value.equals("aceptar") || value.equals("pair"));
    }

    private boolean matches(AccessibilityNodeInfo node) {
        return node != null && node.getWindowId() == window && node.getPackageName() != null
                && SETTINGS.contentEquals(node.getPackageName()) && node.isVisibleToUser()
                && node.isEnabled() && !node.isEditable();
    }

    private AccessibilityNodeInfo focusableRow(AccessibilityNodeInfo title) {
        AccessibilityNodeInfo node = AccessibilityNodeInfo.obtain(title);
        for (int depth = 0; node != null && depth < 4; depth++) {
            if (!matches(node)) break;
            if (node.isFocusable()) return node;
            AccessibilityNodeInfo parent = node.getParent();
            node.recycle();
            node = parent;
        }
        if (node != null) node.recycle();
        return null;
    }

    private boolean select(AccessibilityNodeInfo root) {
        if (!matches(root)) return false;
        List<AccessibilityNodeInfo> titles = root.findAccessibilityNodeInfosByViewId(TITLE);
        AccessibilityNodeInfo pair = null, cancel = null;
        try {
            if (titles.size() != 2) return false;
            String affirmative = resource("bluetooth_pair");
            String negative = resource("bluetooth_cancel");
            for (AccessibilityNodeInfo title : titles) {
                if (!matches(title) || !TITLE.equals(title.getViewIdResourceName())) return false;
                String value = normalize(title.getText());
                if (positive(value, affirmative) && pair == null) pair = focusableRow(title);
                else if (!value.isEmpty() && (value.equals(negative) || value.equals("cancelar")
                        || value.equals("cancel")) && cancel == null) cancel = focusableRow(title);
                else return false;
            }
            if (pair == null || cancel == null || pair.equals(cancel)) return false;
            if (pair.isFocused() || cancel.isFocused()) {
                Log.d(TAG, "already-focused");
                return true;
            }
            if (!pair.performAction(AccessibilityNodeInfo.ACTION_FOCUS)) return false;
            Log.d(TAG, "focused");
            return true;
        } finally {
            for (AccessibilityNodeInfo title : titles) title.recycle();
            if (pair != null) pair.recycle();
            if (cancel != null) cancel.recycle();
        }
    }

    private void focus() {
        if (tries == 0) return;
        AccessibilityNodeInfo root = null;
        try {
            root = getRootInActiveWindow();
            if (select(root)) { cancel(); return; }
        } catch (RuntimeException stale) { /* Window not ready or gone. */ }
        finally { if (root != null) root.recycle(); }
        if (--tries > 0) handler.postDelayed(attempt, 145);
        else Log.d(TAG, "no-target");
    }

    @Override public void onInterrupt() { cancel(); }
    @Override public void onDestroy() {
        cancel();
        if (active == this) active = null;
        super.onDestroy();
    }
}
