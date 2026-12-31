package io.github.joelyeen.mekanismfabric.compat.client.inject;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.joelyeen.mekanismfabric.compat.client.settings.IKeyConflictContext;
import io.github.joelyeen.mekanismfabric.compat.client.settings.KeyConflictContext;
import io.github.joelyeen.mekanismfabric.compat.client.settings.KeyModifier;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;

/** NeoForge conflict-context and key-modifier methods exposed on key mappings. */
public interface IKeyMappingExtension {

    default IKeyConflictContext getKeyConflictContext() {
        return KeyConflictContext.UNIVERSAL;
    }

    default KeyModifier getKeyModifier() {
        return KeyModifier.NONE;
    }

    default InputConstants.Key getKey() {
        return KeyMappingHelper.getBoundKeyOf((KeyMapping) this);
    }

    default boolean isConflictContextAndModifierActive() {
        IKeyConflictContext context = getKeyConflictContext();
        return context.isActive() && getKeyModifier().isActive(context);
    }
}
