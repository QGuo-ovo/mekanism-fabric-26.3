package io.github.joelyeen.mekanismfabric.compat.client.recipebook;

/** Factory for recipe viewer overlay buttons. */
@FunctionalInterface
public interface RecipeOverlayButtonCreator {

    Object create(Object parent, int x, int y, Object id, Object recipe, Object context, boolean craftable);
}
