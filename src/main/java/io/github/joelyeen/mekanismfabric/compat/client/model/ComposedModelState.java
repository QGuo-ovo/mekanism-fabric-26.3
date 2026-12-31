package io.github.joelyeen.mekanismfabric.compat.client.model;

import java.util.Objects;
import com.mojang.math.Transformation;
import net.minecraft.client.renderer.block.dispatch.ModelState;

/** Model state combining another model state with an extra transformation. */
public record ComposedModelState(ModelState first, Transformation extra) implements ModelState {

    public ComposedModelState {
        Objects.requireNonNull(first, "first");
        Objects.requireNonNull(extra, "extra");
    }

    @Override
    public Transformation transformation() {
        return first.transformation().compose(extra);
    }
}
