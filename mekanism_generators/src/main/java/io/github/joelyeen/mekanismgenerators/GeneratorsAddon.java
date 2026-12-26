package io.github.joelyeen.mekanismgenerators;

import io.github.joelyeen.mekanismfabric.compat.bus.IEventBus;
import io.github.joelyeen.mekanismfabric.compat.config.ModContainer;
import io.github.joelyeen.mekanismfabric.compat.registry.CompatBootstrap;
import mekanism.generators.common.MekanismGenerators;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Entrypoint {@code mekanism_addon} (see {@code fabric.mod.json}), invoked by the base mod's {@code Mekanism#onInitialize} after the upstream
 * Mekanism constructor ran and BEFORE {@code CompatBootstrap.fireRegistration()}.
 * <p>
 * This is the equivalent of NeoForge constructing the {@code @Mod("mekanismgenerators")} class: the constructor only adds its DeferredRegisters and
 * listeners to the shared mod bus. Because Mekanism's constructor ran first, Mekanism's blocks/items/tabs/modules are registered before the
 * generators' ones (the generators registries depend on them), exactly like in the bundled version of the port.
 * <p>
 * It is a plain {@link Runnable} so the base mod needs no type from this mod.
 */
public final class GeneratorsAddon implements Runnable {

    private static final Logger LOGGER = LoggerFactory.getLogger("Mekanism/Generators");
    private static boolean constructed;

    /** {@return whether the base mod has invoked this addon (checked by {@link MekanismGeneratorsFabric})} */
    static boolean hasRun() {
        return constructed;
    }

    @Override
    public void run() {
        if (constructed) {
            return;
        }
        constructed = true;
        LOGGER.info("Constructing Mekanism: Generators");
        //Connected textures: the multiblock groups must be known before the first generators block is constructed (they add block state properties)
        GeneratorsCtm.register();
        IEventBus modBus = CompatBootstrap.MOD_BUS;
        new MekanismGenerators(new ModContainer(MekanismGenerators.MODID), modBus);
    }
}
