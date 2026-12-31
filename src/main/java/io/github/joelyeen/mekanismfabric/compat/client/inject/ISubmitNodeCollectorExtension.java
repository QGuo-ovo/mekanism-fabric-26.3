package io.github.joelyeen.mekanismfabric.compat.client.inject;

import io.github.joelyeen.mekanismfabric.compat.client.effects.SpecialSubmits;
import io.github.joelyeen.mekanismfabric.compat.client.submit.RenderPhaseKey;

/** Custom phase submission extension for ordered submit node collectors. */
public interface ISubmitNodeCollectorExtension {

    default void submitSpecial(RenderPhaseKey<?> phase, Object submit) {
        SpecialSubmits.submit(this, phase, submit);
    }
}
