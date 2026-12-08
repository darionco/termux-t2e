package com.termux.view;

import android.os.SystemClock;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;

final class T2eInputHelper {
    private static final String DEVICE_TOUCHPAD = "touchPad";
    private static final String DEVICE_TITAN_KEY = "TitanKey";

    private static final int SCAN_ALT = 56;
    private static final int SCAN_SYM = 253;
    private static final int SCAN_FN = 251;
    private static final int SCAN_RIGHT_SHIFT = 54;
    private static final int SCAN_LEFT_SHIFT = 42;
    private static final int SCAN_ENTER = 28;

    private static final float SCROLL_THRESHOLD_PX = 150f;
    private static final float SCROLL_GAIN = 1.6f;
    private static final long TYPING_COOLDOWN_MS = 250L;

    private boolean mSymCtrlDown;
    private boolean mAltDown;
    private boolean mLeftShiftDown;
    private long mLastKeyEventMs;

    private boolean mTouchPending;
    private boolean mTouchActive;
    private float mTouchStartX;
    private float mTouchStartY;
    private float mActiveOriginY;
    private float mCenterX;
    private float mCenterY;
    private float mLastSynthY;
    private long mSynthDownTime;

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
        return mSymCtrlDown;
    }

    boolean isAltDown() {
        return mAltDown;
    }

    boolean isLeftShiftDown() {
        return mLeftShiftDown;
    }

    void resetModifiers() {
        mSymCtrlDown = false;
        mAltDown = false;
        mLeftShiftDown = false;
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
        final int action = event.getActionMasked();
        final long now = SystemClock.uptimeMillis();
        final long eventTime = event.getEventTime();
        final boolean inTypingCooldown = mLastKeyEventMs > 0 && (now - mLastKeyEventMs) < TYPING_COOLDOWN_MS;

        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (mTouchActive) {
                dispatchSynthTouch(view, action, eventTime, mCenterX, mLastSynthY);
            }
            mTouchPending = false;
            mTouchActive = false;
            return true;
        }

        final float x = event.getX();
        final float y = event.getY();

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

                if (adx > SCROLL_THRESHOLD_PX && ady < SCROLL_THRESHOLD_PX * 0.5f) {
                    mTouchStartX = x;
                    mTouchStartY = y;
                } else if (ady >= SCROLL_THRESHOLD_PX && ady >= adx) {
                    mTouchPending = false;
                    mTouchActive = true;
                    mActiveOriginY = y;
                    mCenterX = view.getWidth() > 0 ? view.getWidth() * 0.5f : 540f;
                    mCenterY = view.getHeight() > 0 ? view.getHeight() * 0.5f : 600f;
                    mSynthDownTime = eventTime;
                    float nudgeY = dy > 0 ? 48f : -48f;
                    mLastSynthY = mCenterY;

                    dispatchSynthTouch(view, MotionEvent.ACTION_DOWN, eventTime, mCenterX, mCenterY - nudgeY);
                    dispatchSynthTouch(view, MotionEvent.ACTION_MOVE, eventTime, mCenterX, mCenterY);
                }
                return true;
            }

            if (mTouchActive) {
                float viewH = view.getHeight() > 0 ? view.getHeight() : 1200f;
                float sy = mCenterY + (y - mActiveOriginY) * SCROLL_GAIN;
                if (sy < 50f) sy = 50f;
                if (sy > viewH - 50f) sy = viewH - 50f;
                mLastSynthY = sy;
                dispatchSynthTouch(view, MotionEvent.ACTION_MOVE, eventTime, mCenterX, sy);
            }
        }

        return true;
    }

    boolean handlePreImeKey(TerminalView view, KeyEvent event) {
        if (!isTitanKey(event)) return false;
        recordPhysicalKeyEvent(event);

        final int scan = event.getScanCode();
        final boolean down = event.getAction() == KeyEvent.ACTION_DOWN;

        if (scan == SCAN_SYM) {
            mSymCtrlDown = down;
            return true;
        }
        if (scan == SCAN_ALT) {
            mAltDown = down;
            return true;
        }
        if (scan == SCAN_LEFT_SHIFT) {
            mLeftShiftDown = down;
            return false;
        }
        if (scan == SCAN_FN) {
            if (down && event.getRepeatCount() == 0 && view.mEmulator != null) {
                view.handleKeyCode(KeyEvent.KEYCODE_ESCAPE, 0);
            }
            return true;
        }
        if (scan == SCAN_RIGHT_SHIFT) {
            if (down && view.mEmulator != null) {
                int keyMod = 0;
                if (mSymCtrlDown || event.isCtrlPressed()) keyMod |= com.termux.terminal.KeyHandler.KEYMOD_CTRL;
                if (mLeftShiftDown || event.isShiftPressed()) keyMod |= com.termux.terminal.KeyHandler.KEYMOD_SHIFT;
                if (mAltDown) keyMod |= com.termux.terminal.KeyHandler.KEYMOD_ALT;
                view.handleKeyCode(KeyEvent.KEYCODE_TAB, keyMod);
            }
            return true;
        }
        return false;
    }

    boolean handleKeyDown(TerminalView view, int keyCode, KeyEvent event, boolean controlDown, boolean shiftDown) {
        if (!isTitanKey(event)) return false;
        recordPhysicalKeyEvent(event);

        final int scan = event.getScanCode();
        if (scan == SCAN_SYM) {
            mSymCtrlDown = true;
            return true;
        }
        if (scan == SCAN_ALT) {
            mAltDown = true;
            return true;
        }
        if (scan == SCAN_LEFT_SHIFT) {
            mLeftShiftDown = true;
            return false;
        }
        if (scan == SCAN_FN) {
            if (event.getRepeatCount() == 0) {
                view.handleKeyCode(KeyEvent.KEYCODE_ESCAPE, 0);
            }
            return true;
        }
        if (scan == SCAN_RIGHT_SHIFT) {
            int keyMod = 0;
            if (controlDown) keyMod |= com.termux.terminal.KeyHandler.KEYMOD_CTRL;
            if (shiftDown) keyMod |= com.termux.terminal.KeyHandler.KEYMOD_SHIFT;
            if (mAltDown) keyMod |= com.termux.terminal.KeyHandler.KEYMOD_ALT;
            view.handleKeyCode(KeyEvent.KEYCODE_TAB, keyMod);
            return true;
        }

        if (scan == SCAN_ENTER && !controlDown && (shiftDown || mLeftShiftDown) && !mAltDown) {
            if (view.mTermSession != null) {
                view.mTermSession.write("\n");
            }
            return true;
        }

        if (mAltDown && !controlDown) {
            boolean shifted = shiftDown || mLeftShiftDown;
            int mapped = mapTitanAltSymbol(keyCode, shifted);
            if (mapped != 0) {
                view.inputCodePoint(event.getDeviceId(), mapped, false, false);
                return true;
            }
        }

        return false;
    }

    boolean handleKeyUp(KeyEvent event) {
        if (!isTitanKey(event)) return false;
        recordPhysicalKeyEvent(event);

        final int scan = event.getScanCode();
        if (scan == SCAN_SYM) {
            mSymCtrlDown = false;
            return true;
        }
        if (scan == SCAN_ALT) {
            mAltDown = false;
            return true;
        }
        if (scan == SCAN_LEFT_SHIFT) {
            mLeftShiftDown = false;
            return false;
        }
        return scan == SCAN_FN || scan == SCAN_RIGHT_SHIFT;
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
