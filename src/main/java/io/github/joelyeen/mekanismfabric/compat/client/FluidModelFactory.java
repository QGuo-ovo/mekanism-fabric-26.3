package io.github.joelyeen.mekanismfabric.compat.client;

import com.mojang.blaze3d.platform.Transparency;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Bakes vanilla {@link FluidModel}s directly from {@link FluidTextureFallback} entries using vanilla's public record types
 * (no reflective constructor probing). The baked layer and translucency flags follow the same rules as
 * {@link net.minecraft.client.renderer.block.FluidModel.Unbaked#bake}, so placed Mekanism fluids render like water or lava
 * depending on their sprite alpha.
 */
public final class FluidModelFactory {

    private static final Logger LOGGER = LoggerFactory.getLogger("mekanism/fluid-model");
    private static final Identifier OVERLAY = Identifier.withDefaultNamespace("block/water_overlay");

    private record Cached(FluidTextureFallback.Entry source, TextureAtlasSprite still, FluidModel model) {
    }

    private static final ConcurrentMap<Fluid, Cached> CACHE = new ConcurrentHashMap<>();
    private static final Set<Fluid> WARNED_MISSING = ConcurrentHashMap.newKeySet();

    private FluidModelFactory() {
    }

    /** @return the baked model for a fluid registered in {@link FluidTextureFallback}, or {@code null} for vanilla/unknown fluids. */
    public static @Nullable FluidModel get(Fluid fluid) {
        if (fluid == null) {
            return null;
        }
        FluidTextureFallback.Entry entry = FluidTextureFallback.get(fluid);
        if (entry == null) {
            return null;
        }
        Cached cached = CACHE.get(fluid);
        try {
            TextureAtlas atlas = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS);
            TextureAtlasSprite still = atlas.getSprite(entry.still());
            if (cached != null && cached.still() == still && cached.source().equals(entry)) {
                return cached.model();
            }
            TextureAtlasSprite flowing = atlas.getSprite(entry.flowing());
            TextureAtlasSprite overlay = atlas.getSprite(OVERLAY);
            FluidModel model = build(still, flowing, overlay, entry.color());
            if (model != null) {
                CACHE.put(fluid, new Cached(entry, still, model));
                WARNED_MISSING.remove(fluid);
            }
            return model;
        } catch (RuntimeException | LinkageError e) {
            if (WARNED_MISSING.add(fluid)) {
                LOGGER.error("Failed to build fluid model for {} with textures {}/{}", fluid, entry.still(), entry.flowing(), e);
            }
            return cached == null ? null : cached.model();
        }
    }

    private static @Nullable FluidModel build(TextureAtlasSprite still, TextureAtlasSprite flowing, TextureAtlasSprite overlay, int color) {
        Objects.requireNonNull(still, "still");
        Objects.requireNonNull(flowing, "flowing");
        //Mirror vanilla FluidModel.Unbaked.bake: forceTranslucent = false so sprite alpha drives transparency, overlay participates in layer selection.
        Material.Baked stillMat = new Material.Baked(still, false);
        Material.Baked flowingMat = new Material.Baked(flowing, false);
        Material.Baked overlayMat = overlay == null ? null : new Material.Baked(overlay, false);
        Transparency transparency = transparencyOf(stillMat).or(transparencyOf(flowingMat));
        if (overlayMat != null) {
            transparency = transparency.or(transparencyOf(overlayMat));
        }
        ChunkSectionLayer layer = ChunkSectionLayer.byTransparency(transparency);
        BlockTintSource tint = (BlockState state) -> color;
        return new FluidModel(layer, stillMat, flowingMat, overlayMat, tint);
    }

    private static Transparency transparencyOf(Material.Baked material) {
        return material.forceTranslucent() ? Transparency.TRANSLUCENT : material.sprite().transparency();
    }
}
