package io.github.joelyeen.mekanismfabric.compat.client;

import com.mojang.serialization.MapCodec;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import net.minecraft.client.color.item.ItemTintSource;
import net.minecraft.client.color.item.ItemTintSources;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModels;
import net.minecraft.client.renderer.item.properties.conditional.ConditionalItemModelProperties;
import net.minecraft.client.renderer.item.properties.conditional.ConditionalItemModelProperty;
import net.minecraft.client.renderer.item.properties.select.SelectItemModelProperties;
import net.minecraft.client.renderer.item.properties.select.SelectItemModelProperty;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.renderer.special.SpecialModelRenderers;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ExtraCodecs;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Adds modded model/tint/property codecs into vanilla's {@link ExtraCodecs.LateBoundIdMapper} registries.
 * The five standard targets are public static fields on vanilla's bootstrap holders, so they are written directly and
 * strongly typed; arbitrary class names passed to {@link #put(String, Identifier, Object)} resolve their mapper field
 * without per-entry method reflection. Must run before the first item model reload parses codecs.
 */
public final class ModelTypeRegistry {

    private static final Logger LOGGER = LoggerFactory.getLogger("mekanism/model-types");

    public static final String ITEM_MODELS = "net.minecraft.client.renderer.item.ItemModels";
    public static final String SPECIAL_RENDERERS = "net.minecraft.client.renderer.special.SpecialModelRenderers";
    public static final String TINT_SOURCES = "net.minecraft.client.color.item.ItemTintSources";
    public static final String[] SELECT_PROPERTIES = {
          "net.minecraft.client.renderer.item.properties.select.SelectItemModelProperties"
    };
    public static final String[] CONDITIONAL_PROPERTIES = {
          "net.minecraft.client.renderer.item.properties.conditional.ConditionalItemModelProperties"
    };

    private ModelTypeRegistry() {
    }

    public static void put(String className, Identifier id, Object value) {
        if (className == null) {
            throw new IllegalArgumentException("className must not be null");
        }
        put(new String[]{className}, id, value);
    }

    public static void put(String[] classNames, Identifier id, Object value) {
        if (classNames == null || id == null || value == null) {
            LOGGER.warn("Skipping model type registration with null input (id={}, value={})", id, value);
            return;
        }
        for (String className : classNames) {
            if (className == null) {
                continue;
            }
            switch (className) {
                case ITEM_MODELS -> {
                    ItemModels.ID_MAPPER.put(id, asCodec(value, "item model"));
                    return;
                }
                case SPECIAL_RENDERERS -> {
                    SpecialModelRenderers.ID_MAPPER.put(id, asSpecialCodec(value));
                    return;
                }
                case TINT_SOURCES -> {
                    ItemTintSources.ID_MAPPER.put(id, asTintCodec(value));
                    return;
                }
                default -> {
                    if (SELECT_PROPERTIES.length == 1 && SELECT_PROPERTIES[0].equals(className)) {
                        SelectItemModelProperties.ID_MAPPER.put(id, asSelectType(value));
                        return;
                    }
                    if (CONDITIONAL_PROPERTIES.length == 1 && CONDITIONAL_PROPERTIES[0].equals(className)) {
                        ConditionalItemModelProperties.ID_MAPPER.put(id, asConditionalCodec(value));
                        return;
                    }
                    if (putIntoMapperClass(className, id, value)) {
                        return;
                    }
                }
            }
        }
        LOGGER.warn("No LateBoundIdMapper found in any of {} for model id {}", java.util.Arrays.toString(classNames), id);
    }

    @SuppressWarnings("unchecked")
    private static MapCodec<? extends ItemModel.Unbaked> asCodec(Object value, String kind) {
        if (!(value instanceof MapCodec<?>)) {
            throw new IllegalArgumentException("Expected MapCodec for " + kind + " but got " + value.getClass().getName());
        }
        return (MapCodec<? extends ItemModel.Unbaked>) value;
    }

    @SuppressWarnings("unchecked")
    private static MapCodec<? extends SpecialModelRenderer.Unbaked<?>> asSpecialCodec(Object value) {
        return (MapCodec<? extends SpecialModelRenderer.Unbaked<?>>) asRawMapCodec(value, "special renderer");
    }

    @SuppressWarnings("unchecked")
    private static MapCodec<? extends ItemTintSource> asTintCodec(Object value) {
        return (MapCodec<? extends ItemTintSource>) asRawMapCodec(value, "item tint source");
    }

    @SuppressWarnings("unchecked")
    private static MapCodec<? extends ConditionalItemModelProperty> asConditionalCodec(Object value) {
        return (MapCodec<? extends ConditionalItemModelProperty>) asRawMapCodec(value, "conditional item property");
    }

    private static MapCodec<?> asRawMapCodec(Object value, String kind) {
        if (!(value instanceof MapCodec<?>)) {
            throw new IllegalArgumentException("Expected MapCodec for " + kind + " but got " + value.getClass().getName());
        }
        return (MapCodec<?>) value;
    }

    @SuppressWarnings("unchecked")
    private static SelectItemModelProperty.Type<?, ?> asSelectType(Object value) {
        return (SelectItemModelProperty.Type<?, ?>) value;
    }

    /** Fallback for callers passing a custom class holding a public/static {@code LateBoundIdMapper}. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static boolean putIntoMapperClass(String className, Identifier id, Object value) {
        try {
            Class<?> clazz = Class.forName(className, true, ModelTypeRegistry.class.getClassLoader());
            for (Field field : clazz.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers()) && ExtraCodecs.LateBoundIdMapper.class.isAssignableFrom(field.getType())) {
                    field.setAccessible(true);
                    ExtraCodecs.LateBoundIdMapper mapper = (ExtraCodecs.LateBoundIdMapper) field.get(null);
                    if (mapper != null) {
                        mapper.put(id, value);
                        return true;
                    }
                }
            }
        } catch (ClassNotFoundException ignored) {
            //Unknown holder class name: caller may pass several candidates, the outer loop reports failure if none match.
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOGGER.error("Failed to register {} in {}", id, className, e);
            return true;
        }
        return false;
    }
}
