package io.github.joelyeen.mekanismfabric.compat.client.settings;

import com.mojang.blaze3d.platform.InputConstants;

/** Modifier key required by a key binding. */
public enum KeyModifier {
    CONTROL(InputConstants.KEY_LCONTROL, InputConstants.KEY_RCONTROL),
    SHIFT(InputConstants.KEY_LSHIFT, InputConstants.KEY_RSHIFT),
    ALT(InputConstants.KEY_LALT, InputConstants.KEY_RALT),
    NONE(-1, -1);

    private final int left;
    private final int right;

    KeyModifier(int left, int right) {
        this.left = left;
        this.right = right;
    }

    public boolean isActive(IKeyConflictContext context) {
        return this == NONE || InputConstants.isKeyDown(left) || InputConstants.isKeyDown(right);
    }

    public static boolean isKeyCodeModifier(InputConstants.Key key) {
        if (key == null || key.getType() != InputConstants.Type.KEYBOARD) {
            return false;
        }
        int code = key.getValue();
        return code == CONTROL.left || code == CONTROL.right
              || code == SHIFT.left || code == SHIFT.right
              || code == ALT.left || code == ALT.right;
    }
}
