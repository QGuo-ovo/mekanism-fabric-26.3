package io.github.joelyeen.mekanismfabric.mixin;

import io.github.joelyeen.mekanismfabric.compat.client.inject.IEntityRenderStateExtension;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.util.context.ContextKey;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(EntityRenderState.class)
public abstract class EntityRenderStateExtensionsMixin implements IEntityRenderStateExtension {

    //Lazily allocated: render states are created for every visible entity every frame, but only MekaSuit wearers ever store data here
    @Unique
    private Map<ContextKey<?>, Object> mekanism$renderData;
    @Unique
    private Map<String, Boolean> mekanism$partVisibility;

    @Override
    public <T> void setRenderData(ContextKey<T> key, T value) {
        if (value == null) {
            if (mekanism$renderData != null) {
                mekanism$renderData.remove(key);
            }
        } else {
            if (mekanism$renderData == null) {
                mekanism$renderData = new HashMap<>(4);
            }
            mekanism$renderData.put(key, value);
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T getRenderData(ContextKey<T> key) {
        return mekanism$renderData == null ? null : (T) mekanism$renderData.get(key);
    }

    @Override
    public void overrideModelPartVisibility(String part, boolean visible) {
        if (mekanism$partVisibility == null) {
            mekanism$partVisibility = new HashMap<>(8);
        }
        mekanism$partVisibility.put(part, visible);
    }

    @Override
    public Map<String, Boolean> getModelPartVisibilityOverrides() {
        return mekanism$partVisibility == null ? Collections.emptyMap() : mekanism$partVisibility;
    }
}
