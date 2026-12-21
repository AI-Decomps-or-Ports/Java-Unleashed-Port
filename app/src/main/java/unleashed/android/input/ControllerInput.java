package unleashed.android.input;

import android.util.SparseArray;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;

/**
 * Keyboard, d-pad and gamepad input (Retroid Pocket built-in controls, Bluetooth controllers) for
 * the game screen: keys go through the {@link KeyMap}; the left stick and the hat become d-pad
 * directions, and analog triggers become L2 / R2, then also go through the map.
 *
 * <p>Back sends its mapped key (the right soft key: pause / back) and leaves the game when held
 * ({@link #LONG_PRESS_MS}) or pressed twice quickly ({@link #DOUBLE_BACK_MS}), since gesture
 * navigation can't hold Back. Call from the UI thread.
 */
public final class ControllerInput {
    /** Holding Back this long leaves the game. */
    public static final long LONG_PRESS_MS = 800;
    /** A second Back within this time of the first one's release leaves the game. */
    public static final long DOUBLE_BACK_MS = 350;

    /** Offset that keeps hat directions apart from stick directions as router sources. */
    private static final int HAT_SOURCE_OFFSET = 0x1000;

    private final InputRouter router;
    private final Runnable onLeave;
    private volatile KeyMap keyMap;

    /** Per input device: [stick directions, hat directions, triggers (bit 0 = L2, bit 1 = R2)]. */
    private final SparseArray<int[]> axisState = new SparseArray<>();

    private long lastBackUpTime = -DOUBLE_BACK_MS * 10;
    private boolean leaving;

    public ControllerInput(InputRouter router, KeyMap keyMap, Runnable onLeave) {
        this.router = router;
        this.keyMap = keyMap;
        this.onLeave = onLeave;
    }

    public void setKeyMap(KeyMap keyMap) {
        router.releaseAll();
        this.keyMap = keyMap;
    }

    public KeyMap keyMap() {
        return keyMap;
    }

    /** Handles a key event; returns false for keys the game doesn't use (volume, ...). */
    public boolean onKeyEvent(KeyEvent e) {
        int keyCode = e.getKeyCode();
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            return onBack(e);
        }
        int midp = keyMap.get(keyCode);
        if (midp == 0) {
            return false;
        }
        long source = InputRouter.keySource(e.getDeviceId(), keyCode);
        switch (e.getAction()) {
            case KeyEvent.ACTION_DOWN:
                if (e.getRepeatCount() == 0) {
                    router.press(source, midp);
                }
                return true;
            case KeyEvent.ACTION_UP:
                router.release(source);
                return true;
            default:
                return true;
        }
    }

    private boolean onBack(KeyEvent e) {
        long source = InputRouter.keySource(e.getDeviceId(), KeyEvent.KEYCODE_BACK);
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            if (e.getRepeatCount() == 0) {
                if (e.getEventTime() - lastBackUpTime <= DOUBLE_BACK_MS) {
                    leave();
                    return true;
                }
                router.press(source, keyMap.get(KeyEvent.KEYCODE_BACK));
            } else if (e.getEventTime() - e.getDownTime() >= LONG_PRESS_MS) {
                leave();
            }
        } else if (e.getAction() == KeyEvent.ACTION_UP) {
            router.release(source);
            if (!e.isCanceled()) {
                lastBackUpTime = e.getEventTime();
            }
        }
        return true;
    }

    private void leave() {
        if (!leaving) {
            leaving = true;
            router.releaseAll();
            onLeave.run();
        }
    }

    /** Handles stick, hat and trigger motion; returns false for other motion events. */
    public boolean onGenericMotionEvent(MotionEvent e) {
        int src = e.getSource();
        boolean joystick = (src & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK;
        boolean gamepad = (src & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD;
        if (!(joystick || gamepad) || e.getAction() != MotionEvent.ACTION_MOVE) {
            return false;
        }
        int deviceId = e.getDeviceId();
        int[] state = axisState.get(deviceId);
        if (state == null) {
            state = new int[3];
            axisState.put(deviceId, state);
        }
        InputDevice device = e.getDevice();

        // Left stick → d-pad.
        float x = centered(e, device, MotionEvent.AXIS_X);
        float y = centered(e, device, MotionEvent.AXIS_Y);
        float dz = Math.max(AxisDirections.STICK_DEAD_ZONE, Math.max(flat(device, e, MotionEvent.AXIS_X),
                flat(device, e, MotionEvent.AXIS_Y)));
        state[0] = applyDirections(deviceId, state[0], AxisDirections.fromAxes(x, y, dz), 0);

        // Hat (many controllers' d-pad) → d-pad.
        float hx = e.getAxisValue(MotionEvent.AXIS_HAT_X);
        float hy = e.getAxisValue(MotionEvent.AXIS_HAT_Y);
        state[1] = applyDirections(deviceId, state[1],
                AxisDirections.fromAxes(hx, hy, AxisDirections.HAT_DEAD_ZONE), HAT_SOURCE_OFFSET);

        // Analog triggers → L2 / R2 (some pads send both the axis and the button; the router
        // counts them as separate sources, so that's harmless).
        float l = Math.max(e.getAxisValue(MotionEvent.AXIS_LTRIGGER), e.getAxisValue(MotionEvent.AXIS_BRAKE));
        float r = Math.max(e.getAxisValue(MotionEvent.AXIS_RTRIGGER), e.getAxisValue(MotionEvent.AXIS_GAS));
        int triggers = (l >= AxisDirections.TRIGGER_THRESHOLD ? 1 : 0) | (r >= AxisDirections.TRIGGER_THRESHOLD ? 2 : 0);
        state[2] = applyTrigger(deviceId, state[2], triggers, 1, KeyEvent.KEYCODE_BUTTON_L2);
        state[2] = applyTrigger(deviceId, state[2], triggers, 2, KeyEvent.KEYCODE_BUTTON_R2);
        return true;
    }

    private int applyDirections(int deviceId, int oldDirs, int newDirs, int sourceOffset) {
        if (oldDirs == newDirs) {
            return newDirs;
        }
        KeyMap map = keyMap;
        for (int bit : AxisDirections.ALL) {
            int keyCode = AxisDirections.keyCode(bit);
            long source = InputRouter.axisSource(deviceId, keyCode + sourceOffset);
            if ((oldDirs & bit) != 0 && (newDirs & bit) == 0) {
                router.release(source);
            } else if ((oldDirs & bit) == 0 && (newDirs & bit) != 0) {
                router.press(source, map.get(keyCode));
            }
        }
        return newDirs;
    }

    private int applyTrigger(int deviceId, int oldBits, int newBits, int bit, int keyCode) {
        long source = InputRouter.axisSource(deviceId, keyCode);
        if ((oldBits & bit) != 0 && (newBits & bit) == 0) {
            router.release(source);
            return oldBits & ~bit;
        } else if ((oldBits & bit) == 0 && (newBits & bit) != 0) {
            router.press(source, keyMap.get(keyCode));
            return oldBits | bit;
        }
        return oldBits;
    }

    private static InputDevice.MotionRange range(InputDevice device, MotionEvent e, int axis) {
        if (device == null) {
            return null;
        }
        InputDevice.MotionRange r = device.getMotionRange(axis, e.getSource());
        if (r == null) {
            r = device.getMotionRange(axis, InputDevice.SOURCE_JOYSTICK);
        }
        return r;
    }

    private static float flat(InputDevice device, MotionEvent e, int axis) {
        InputDevice.MotionRange r = range(device, e, axis);
        return r == null ? 0f : r.getFlat();
    }

    private static float centered(MotionEvent e, InputDevice device, int axis) {
        float v = e.getAxisValue(axis); // 0 if the device has no such axis
        return Math.abs(v) > flat(device, e, axis) ? v : 0f;
    }

    /** Forget axis states (after {@link InputRouter#releaseAll}). */
    public void reset() {
        axisState.clear();
        leaving = false;
    }

    /** True if a game controller or a physical keyboard is connected (for touch "auto"). */
    public static boolean hasPhysicalController() {
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice d = InputDevice.getDevice(id);
            if (d == null || d.isVirtual()) {
                continue;
            }
            int s = d.getSources();
            if ((s & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
                    || (s & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
                    || d.getKeyboardType() == InputDevice.KEYBOARD_TYPE_ALPHABETIC && isExternal(d)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isExternal(InputDevice d) {
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            return d.isExternal();
        }
        return true;
    }
}
