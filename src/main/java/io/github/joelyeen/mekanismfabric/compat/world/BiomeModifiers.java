package io.github.joelyeen.mekanismfabric.compat.world;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Objects;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.HolderSetCodec;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

public final class BiomeModifiers {

    private BiomeModifiers() {
    }

    /**
     * Applies a modifier directly through Fabric's {@code BiomeModifications}. Must be called before worldgen runs
     * (and never for modifiers that already exist as {@code fabric/biome_modifier/*.json} datapack entries).
     */
    public static void apply(BiomeModifier modifier) {
        if (modifier instanceof AddFeaturesBiomeModifier addFeatures) {
            for (net.minecraft.core.Holder<PlacedFeature> feature : addFeatures.features()) {
                feature.unwrapKey().ifPresent(key -> BiomeModifications.addFeature(
                      context -> addFeatures.biomes().contains(context.getBiomeHolder()),
                      addFeatures.step(), key));
            }
        }
    }

    /** Adds features to every biome in {@code biomes}. Codec-compatible with NeoForge's {@code add_features} modifier. */
    public record AddFeaturesBiomeModifier(HolderSet<Biome> biomes, HolderSet<PlacedFeature> features, GenerationStep.Decoration step)
          implements BiomeModifier {

        public static final MapCodec<AddFeaturesBiomeModifier> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
              HolderSetCodec.create(Registries.BIOME, Biome.CODEC, false)
                    .fieldOf("biomes").forGetter(AddFeaturesBiomeModifier::biomes),
              HolderSetCodec.create(Registries.PLACED_FEATURE, PlacedFeature.CODEC, false)
                    .fieldOf("features").forGetter(AddFeaturesBiomeModifier::features),
              GenerationStep.Decoration.CODEC.fieldOf("step").forGetter(AddFeaturesBiomeModifier::step)
        ).apply(instance, AddFeaturesBiomeModifier::new));

        public AddFeaturesBiomeModifier {
            Objects.requireNonNull(biomes, "biomes");
            Objects.requireNonNull(features, "features");
            Objects.requireNonNull(step, "step");
        }

        @Override
        public MapCodec<? extends BiomeModifier> codec() {
            return CODEC;
        }
    }
}
