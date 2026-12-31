package io.github.joelyeen.mekanismfabric.compat.client.settings;

import net.minecraft.client.Minecraft;

/** Standard key conflict contexts: everywhere, inside a GUI, or during gameplay. */
public enum KeyConflictContext implements IKeyConflictContext {
    UNIVERSAL {
        @Override
        public boolean isActive() {
            return true;
        }
    },
    GUI {
        @Override
        public boolean isActive() {
            return Minecraft.getInstance().gui.screen() != null;
        }
    },
    IN_GAME {
        @Override
        public boolean isActive() {
            return Minecraft.getInstance().gui.screen() == null;
        }
    };

    @Override
    public boolean conflicts(IKeyConflictContext other) {
        return other != null && (this == UNIVERSAL || other == UNIVERSAL || this == other);
    }
}
