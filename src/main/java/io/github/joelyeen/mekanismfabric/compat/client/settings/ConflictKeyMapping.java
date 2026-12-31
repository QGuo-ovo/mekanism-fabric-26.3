package io.github.joelyeen.mekanismfabric.compat.client.settings;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.joelyeen.mekanismfabric.compat.client.inject.IKeyMappingExtension;
import net.minecraft.client.KeyMapping;

/** Key mapping carrying an explicit conflict context and key modifier. */
public class ConflictKeyMapping extends KeyMapping implements IKeyMappingExtension {

    private final IKeyConflictContext conflictContext;
    private final KeyModifier modifier;

    public ConflictKeyMapping(String name, IKeyConflictContext conflictContext, KeyModifier modifier, InputConstants.Key key, KeyMapping.Category category) {
        super(name, key.getType(), key.getValue(), category);
        this.conflictContext = conflictContext;
        this.modifier = modifier;
    }

    @Override
    public IKeyConflictContext getKeyConflictContext() {
        return conflictContext;
    }

    @Override
    public KeyModifier getKeyModifier() {
        return modifier;
    }

    @Override
    public boolean isConflictContextAndModifierActive() {
        return conflictContext.isActive() && modifier.isActive(conflictContext);
    }
}
