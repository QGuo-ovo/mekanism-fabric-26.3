package io.github.joelyeen.mekanismfabric.compat.transfer.resource;

/** An immutable type of storable resource (item, fluid, chemical, ...) identified by value and data components. */
public interface Resource {

    /** {@return true if this is the empty resource, which is never inserted or extracted} */
    boolean isEmpty();
}
