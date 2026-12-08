package com.termux.view;

import android.content.Context;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;

import com.termux.terminal.KeyHandler;
import com.termux.view.T2eConfig.KeyAction;
import com.termux.view.T2eConfig.KeyProfile;
import com.termux.view.T2eConfig.KeyTrigger;

final class T2eInputHelper {
    private static final String DEVICE_TOUCHPAD = "touchPad";
    private static final String DEVICE_TITAN_KEY = "TitanKey";

    private T2eConfig mConfig;
    private long mConfigVersion = -1L;

    private boolean mCtrlModDown;
    private boolean mAltModDown;
    private boolean mLeftShiftDown;
    private boolean mRightShiftDown;
    private boolean mFnDown;
    private boolean mFnUsedAsCombo;
    private long mLastKeyEventMs;

    private boolean mTouchPending;
    private boolean mTouchActive;
    private float mTouchStartX;
    private float mTouchStartY;
    private float mActiveOriginX;
    private float mActiveOriginY;
    private float mCenterX;
    private float mCenterY;
    private float mLastSynthX;
    private float mLastSynthY;
    private long mSynthDownTime;

    private T2eConfig getConfig(Context context) {
        long ver = T2eConfig.getVersion();
        if (mConfig == null || mConfigVersion != ver) {
            mConfig = T2eConfig.load(context);
            mConfigVersion = ver;
        }
        return mConfig;
    }

    static boolean isTitanTouchPad(MotionEvent event) {
        if (event == null) return false;
        InputDevice dev = event.getDevice();
        return dev != null && DEVICE_TOUCHPAD.equals(dev.getName());
    }

    static boolean isTitanKey(KeyEvent event) {
        if (event == null) return false;
        InputDevice dev = event.getDevice();
        return dev != null && DEVICE_TITAN_KEY.equals(dev.getName());
    }

    void recordPhysicalKeyEvent(KeyEvent event) {
        if (event != null && event.getScanCode() != 0) {
            mLastKeyEventMs = SystemClock.uptimeMillis();
        }
    }

    boolean isCtrlDown() {
        return mCtrlModDown;
    }

    boolean isAltDown() {
        return mAltModDown;
    }

    boolean isShiftDown() {
        return mLeftShiftDown || mRightShiftDown;
    }

    void resetModifiers() {
        mCtrlModDown = false;
        mAltModDown = false;
        mLeftShiftDown = false;
        mRightShiftDown = false;
        mFnDown = false;
        mFnUsedAsCombo = false;
    }

    private void dispatchSynthTouch(TerminalView view, int action, long eventTime, float x, float y) {
        MotionEvent synth = MotionEvent.obtain(mSynthDownTime, eventTime, action, x, y, 0);
        try {
            view.mGestureRecognizer.onTouchEvent(synth);
        } finally {
            synth.recycle();
        }
    }

    boolean handleTouchPadEvent(TerminalView view, MotionEvent event) {
        T2eConfig cfg = getConfig(view.getContext());
        if (!cfg.scrollFilterEnabled) {
            return false;
        }

        final int action = event.getActionMasked();
        final long now = SystemClock.uptimeMillis();
        final long eventTime = event.getEventTime();
        final boolean inTypingCooldown = cfg.typingCooldownMs > 0
            && mLastKeyEventMs > 0
            && (now - mLastKeyEventMs) < cfg.typingCooldownMs;

        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (mTouchActive) {
                dispatchSynthTouch(view, action, eventTime, mLastSynthX, mLastSynthY);
            }
            mTouchPending = false;
            mTouchActive = false;
            return true;
        }

        final float x = event.getX();
        final float y = event.getY();
        final float threshold = cfg.scrollThresholdPx;
        final float gain = cfg.scrollGainPct / 100f;

        if (action == MotionEvent.ACTION_DOWN) {
            mTouchActive = false;
            if (!inTypingCooldown) {
                mTouchStartX = x;
                mTouchStartY = y;
                mTouchPending = true;
            } else {
                mTouchPending = false;
            }
            return true;
        }

        if (action == MotionEvent.ACTION_MOVE) {
            if (!mTouchPending && !mTouchActive) {
                if (!inTypingCooldown) {
                    mTouchStartX = x;
                    mTouchStartY = y;
                    mTouchPending = true;
                }
                return true;
            }

            if (mTouchPending) {
                if (inTypingCooldown) {
                    mTouchPending = false;
                    return true;
                }
                float dx = x - mTouchStartX;
                float dy = y - mTouchStartY;
                float adx = Math.abs(dx);
                float ady = Math.abs(dy);

                boolean activate = cfg.allowHorizontalScroll
                    ? (dx * dx + dy * dy >= threshold * threshold)
                    : (ady >= threshold && ady >= adx);

                if (!cfg.allowHorizontalScroll && adx > threshold && ady < threshold * 0.5f) {
                    mTouchStartX = x;
                    mTouchStartY = y;
                } else if (activate) {
                    mTouchPending = false;
                    mTouchActive = true;
                    mActiveOriginX = x;
                    mActiveOriginY = y;
                    mCenterX = view.getWidth() > 0 ? view.getWidth() * 0.5f : 540f;
                    mCenterY = view.getHeight() > 0 ? view.getHeight() * 0.5f : 600f;
                    mSynthDownTime = eventTime;

                    float nudgeX = 0f;
                    float nudgeY = dy >= 0 ? 48f : -48f;
                    if (cfg.allowHorizontalScroll && adx > ady) {
                        nudgeX = dx >= 0 ? 48f : -48f;
                        nudgeY = 0f;
                    }
                    mLastSynthX = mCenterX;
                    mLastSynthY = mCenterY;

                    dispatchSynthTouch(view, MotionEvent.ACTION_DOWN, eventTime, mCenterX - nudgeX, mCenterY - nudgeY);
                    dispatchSynthTouch(view, MotionEvent.ACTION_MOVE, eventTime, mCenterX, mCenterY);
                }
                return true;
            }

            if (mTouchActive) {
                float viewW = view.getWidth() > 0 ? view.getWidth() : 1080f;
                float viewH = view.getHeight() > 0 ? view.getHeight() : 1200f;
                float sx = cfg.allowHorizontalScroll ? mCenterX + (x - mActiveOriginX) * gain : mCenterX;
                float sy = mCenterY + (y - mActiveOriginY) * gain;
                sx = Math.max(50f, Math.min(viewW - 50f, sx));
                sy = Math.max(50f, Math.min(viewH - 50f, sy));
                mLastSynthX = sx;
                mLastSynthY = sy;
                dispatchSynthTouch(view, MotionEvent.ACTION_MOVE, eventTime, sx, sy);
            }
        }

        return true;
    }

    private int currentModMask(KeyEvent event, int excludeScan) {
        int mask = 0;
        if (mCtrlModDown || event.isCtrlPressed()) mask |= T2eConfig.MOD_CTRL;
        if (mAltModDown) mask |= T2eConfig.MOD_ALT;
        if (mLeftShiftDown || mRightShiftDown || event.isShiftPressed()) mask |= T2eConfig.MOD_SHIFT;
        if (mFnDown && excludeScan != T2eConfig.SCAN_FN) mask |= T2eConfig.MOD_FN;
        return mask;
    }

    private boolean profileUsesFnModifier(KeyProfile profile) {
        for (KeyAction a : KeyAction.values()) {
            KeyTrigger t = profile.get(a);
            if (t.isBound() && (t.modMask & T2eConfig.MOD_FN) != 0) {
                return true;
            }
        }
        return false;
    }

    private KeyAction findDirectAction(KeyProfile profile, int scan, int modMask) {
        KeyAction fallback = null;
        for (KeyAction a : KeyAction.values()) {
            if (a.isModifier) continue;
            KeyTrigger t = profile.get(a);
            if (!t.isBound() || t.scanCode != scan) continue;
            if (t.modMask != 0 && (modMask & t.modMask) == t.modMask) {
                return a;
            }
            if (t.modMask == 0) {
                fallback = a;
            }
        }
        return fallback;
    }

    private boolean executeAction(TerminalView view, KeyAction action, int modMask) {
        if (view.mEmulator == null) return true;
        int keyMod = 0;
        if ((modMask & T2eConfig.MOD_CTRL) != 0) keyMod |= KeyHandler.KEYMOD_CTRL;
        if ((modMask & T2eConfig.MOD_ALT) != 0) keyMod |= KeyHandler.KEYMOD_ALT;
        if ((modMask & T2eConfig.MOD_SHIFT) != 0) keyMod |= KeyHandler.KEYMOD_SHIFT;

        switch (action) {
            case ESCAPE:
                view.handleKeyCode(KeyEvent.KEYCODE_ESCAPE, 0);
                return true;
            case TAB:
                view.handleKeyCode(KeyEvent.KEYCODE_TAB, keyMod);
                return true;
            case NEWLINE:
                if (view.mTermSession != null) {
                    view.mTermSession.write("\n");
                }
                return true;
            case UP:
                view.handleKeyCode(KeyEvent.KEYCODE_DPAD_UP, keyMod);
                return true;
            case DOWN:
                view.handleKeyCode(KeyEvent.KEYCODE_DPAD_DOWN, keyMod);
                return true;
            case LEFT:
                view.handleKeyCode(KeyEvent.KEYCODE_DPAD_LEFT, keyMod);
                return true;
            case RIGHT:
                view.handleKeyCode(KeyEvent.KEYCODE_DPAD_RIGHT, keyMod);
                return true;
            case HOME:
                view.handleKeyCode(KeyEvent.KEYCODE_MOVE_HOME, keyMod);
                return true;
            case END:
                view.handleKeyCode(KeyEvent.KEYCODE_MOVE_END, keyMod);
                return true;
            case PAGE_UP:
                view.handleKeyCode(KeyEvent.KEYCODE_PAGE_UP, keyMod);
                return true;
            case PAGE_DOWN:
                view.handleKeyCode(KeyEvent.KEYCODE_PAGE_DOWN, keyMod);
                return true;
            default:
                return false;
        }
    }

    boolean handlePreImeKey(TerminalView view, KeyEvent event) {
        if (!isTitanKey(event)) return false;
        recordPhysicalKeyEvent(event);

        T2eConfig cfg = getConfig(view.getContext());
        KeyProfile profile = cfg.getActiveProfile();
        final int scan = event.getScanCode();
        final boolean down = event.getAction() == KeyEvent.ACTION_DOWN;

        if (scan == T2eConfig.SCAN_LEFT_SHIFT) {
            mLeftShiftDown = down;
        } else if (scan == T2eConfig.SCAN_RIGHT_SHIFT) {
            KeyTrigger rshiftAction = findDirectAction(profile, scan, 0) != null ? new KeyTrigger(scan, 0) : null;
            if (rshiftAction == null
                && profile.get(KeyAction.CTRL_MOD).scanCode != scan
                && profile.get(KeyAction.ALT_MOD).scanCode != scan) {
                mRightShiftDown = down;
                return false;
            }
        }

        KeyTrigger ctrlTrigger = profile.get(KeyAction.CTRL_MOD);
        if (ctrlTrigger.isBound() && ctrlTrigger.scanCode == scan) {
            mCtrlModDown = down;
            return true;
        }

        KeyTrigger altTrigger = profile.get(KeyAction.ALT_MOD);
        if (altTrigger.isBound() && altTrigger.scanCode == scan) {
            mAltModDown = down;
            return true;
        }

        if (scan == T2eConfig.SCAN_FN && profileUsesFnModifier(profile)) {
            if (down) {
                if (event.getRepeatCount() == 0) {
                    mFnDown = true;
                    mFnUsedAsCombo = false;
                }
            } else {
                boolean wasCombo = mFnUsedAsCombo;
                mFnDown = false;
                mFnUsedAsCombo = false;
                if (!wasCombo) {
                    KeyAction tapAction = findDirectAction(profile, scan, 0);
                    if (tapAction != null) {
                        executeAction(view, tapAction, 0);
                    }
                }
            }
            return true;
        }

        int modMask = currentModMask(event, scan);
        KeyAction action = findDirectAction(profile, scan, modMask);
        if (action != null && (scan == T2eConfig.SCAN_FN || scan == T2eConfig.SCAN_SYM || scan == T2eConfig.SCAN_RIGHT_SHIFT)) {
            if (down && (event.getRepeatCount() == 0 || action != KeyAction.ESCAPE)) {
                executeAction(view, action, modMask & ~T2eConfig.MOD_FN);
            }
            return true;
        }

        return false;
    }

    boolean handleKeyDown(TerminalView view, int keyCode, KeyEvent event, boolean controlDown, boolean shiftDown) {
        if (!isTitanKey(event)) return false;
        recordPhysicalKeyEvent(event);

        T2eConfig cfg = getConfig(view.getContext());
        KeyProfile profile = cfg.getActiveProfile();
        final int scan = event.getScanCode();

        if (scan == T2eConfig.SCAN_LEFT_SHIFT) {
            mLeftShiftDown = true;
            return false;
        }

        KeyTrigger ctrlTrigger = profile.get(KeyAction.CTRL_MOD);
        if (ctrlTrigger.isBound() && ctrlTrigger.scanCode == scan) {
            mCtrlModDown = true;
            return true;
        }

        KeyTrigger altTrigger = profile.get(KeyAction.ALT_MOD);
        if (altTrigger.isBound() && altTrigger.scanCode == scan) {
            mAltModDown = true;
            return true;
        }

        int modMask = currentModMask(event, scan);
        if (controlDown) modMask |= T2eConfig.MOD_CTRL;
        if (shiftDown) modMask |= T2eConfig.MOD_SHIFT;

        KeyAction action = findDirectAction(profile, scan, modMask);
        if (action != null) {
            KeyTrigger t = profile.get(action);
            if ((t.modMask & T2eConfig.MOD_FN) != 0) {
                mFnUsedAsCombo = true;
            }
            int passMods = modMask & ~t.modMask & ~T2eConfig.MOD_FN;
            return executeAction(view, action, passMods);
        }

        if (profile.altSymbolLayer && mAltModDown && !controlDown) {
            boolean shifted = shiftDown || isShiftDown();
            int mapped = mapTitanAltSymbol(keyCode, shifted);
            if (mapped != 0) {
                view.inputCodePoint(event.getDeviceId(), mapped, false, false);
                return true;
            }
        }

        return false;
    }

    boolean handleKeyUp(TerminalView view, KeyEvent event) {
        if (!isTitanKey(event)) return false;
        recordPhysicalKeyEvent(event);

        T2eConfig cfg = getConfig(view.getContext());
        KeyProfile profile = cfg.getActiveProfile();
        final int scan = event.getScanCode();

        if (scan == T2eConfig.SCAN_LEFT_SHIFT) {
            mLeftShiftDown = false;
            return false;
        }
        if (scan == T2eConfig.SCAN_RIGHT_SHIFT && mRightShiftDown) {
            mRightShiftDown = false;
            return false;
        }

        KeyTrigger ctrlTrigger = profile.get(KeyAction.CTRL_MOD);
        if (ctrlTrigger.isBound() && ctrlTrigger.scanCode == scan) {
            mCtrlModDown = false;
            return true;
        }

        KeyTrigger altTrigger = profile.get(KeyAction.ALT_MOD);
        if (altTrigger.isBound() && altTrigger.scanCode == scan) {
            mAltModDown = false;
            return true;
        }

        if (scan == T2eConfig.SCAN_FN && mFnDown) {
            mFnDown = false;
            mFnUsedAsCombo = false;
            return true;
        }

        KeyAction action = findDirectAction(profile, scan, 0);
        return action != null && (scan == T2eConfig.SCAN_FN || scan == T2eConfig.SCAN_SYM || scan == T2eConfig.SCAN_RIGHT_SHIFT);
    }

    private static int mapTitanAltSymbol(int keyCode, boolean shifted) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_A: return shifted ? '%' : '*';
            case KeyEvent.KEYCODE_B: return shifted ? '&' : '!';
            case KeyEvent.KEYCODE_C: return shifted ? 0 : '9';
            case KeyEvent.KEYCODE_D: return shifted ? 0 : '5';
            case KeyEvent.KEYCODE_E: return shifted ? 0 : '2';
            case KeyEvent.KEYCODE_F: return shifted ? 0 : '6';
            case KeyEvent.KEYCODE_G: return shifted ? 0 : '/';
            case KeyEvent.KEYCODE_H: return shifted ? ';' : ':';
            case KeyEvent.KEYCODE_I: return shifted ? '=' : '-';
            case KeyEvent.KEYCODE_J: return shifted ? '{' : '#';
            case KeyEvent.KEYCODE_K: return shifted ? '}' : '\'';
            case KeyEvent.KEYCODE_L: return shifted ? '\\' : '"';
            case KeyEvent.KEYCODE_M: return shifted ? '>' : '.';
            case KeyEvent.KEYCODE_N: return shifted ? '<' : ',';
            case KeyEvent.KEYCODE_O: return shifted ? 0 : '+';
            case KeyEvent.KEYCODE_P: return shifted ? '$' : '@';
            case KeyEvent.KEYCODE_Q: return shifted ? '`' : '0';
            case KeyEvent.KEYCODE_R: return shifted ? 0 : '3';
            case KeyEvent.KEYCODE_S: return shifted ? 0 : '4';
            case KeyEvent.KEYCODE_T: return shifted ? '[' : '(';
            case KeyEvent.KEYCODE_U: return shifted ? '|' : '_';
            case KeyEvent.KEYCODE_V: return shifted ? '~' : '?';
            case KeyEvent.KEYCODE_W: return shifted ? '^' : '1';
            case KeyEvent.KEYCODE_X: return shifted ? 0 : '8';
            case KeyEvent.KEYCODE_Y: return shifted ? ']' : ')';
            case KeyEvent.KEYCODE_Z: return shifted ? 0 : '7';
            default: return 0;
        }
    }
}
