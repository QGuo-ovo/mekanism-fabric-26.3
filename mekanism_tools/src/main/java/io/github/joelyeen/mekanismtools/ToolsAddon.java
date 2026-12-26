package io.github.joelyeen.mekanismtools;

import io.github.joelyeen.mekanismfabric.compat.bus.IEventBus;
import io.github.joelyeen.mekanismfabric.compat.config.ModContainer;
import io.github.joelyeen.mekanismfabric.compat.registry.CompatBootstrap;
import mekanism.tools.common.MekanismTools;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Entrypoint {@code mekanism_addon} (see {@code fabric.mod.json}), invoked by the base mod's {@code Mekanism#onInitialize} after the upstream
 * Mekanism constructor ran and BEFORE {@code CompatBootstrap.fireRegistration()}.
 * <p>
 * This is the equivalent of NeoForge constructing the {@code @Mod("mekanismtools")} class: the constructor only adds its DeferredRegisters and
 * listeners to the shared mod bus. Because Mekanism's constructor ran first, Mekanism's blocks/items/tabs are registered before the
 * tools' ones (the tools registries depend on them), exactly like in the bundled version of the port.
 * <p>
 * It is a plain {@link Runnable} so the base mod needs no type from this mod.
 */
public final class ToolsAddon implements Runnable {

    private static final Logger LOGGER = LoggerFactory.getLogger("Mekanism/Tools");
    private static boolean constructed;

    /** {@return whether the base mod has invoked this addon (checked by {@link MekanismToolsFabric})} */
    static boolean hasRun() {
        return constructed;
    }

    @Override
    public void run() {
        if (constructed) {
            return;
        }
        constructed = true;
        LOGGER.info("Constructing Mekanism: Tools");
        IEventBus modBus = CompatBootstrap.MOD_BUS;
        new MekanismTools(new ModContainer(MekanismTools.MODID), modBus);
    }
}
