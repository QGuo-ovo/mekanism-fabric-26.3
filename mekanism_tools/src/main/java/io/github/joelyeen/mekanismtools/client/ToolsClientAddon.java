package io.github.joelyeen.mekanismtools.client;

import io.github.joelyeen.mekanismfabric.compat.NeoForge;
import io.github.joelyeen.mekanismfabric.compat.config.ModContainer;
import io.github.joelyeen.mekanismfabric.compat.registry.CompatBootstrap;
import mekanism.tools.client.ToolsClient;
import mekanism.tools.client.ToolsClientRegistration;
import mekanism.tools.common.MekanismTools;

/**
 * Entrypoint {@code mekanism_addon_client}, invoked by the base mod's {@code MekanismClient#onInitializeClient} before {@code ClientBootstrap.init()}.
 * <ul>
 *     <li>Equivalent of the {@code @Mod(value = "mekanismtools", dist = Dist.CLIENT)} class: {@link ToolsClient} only stores the config screen
 *     and mod display info extension points.</li>
 *     <li>Registers the {@code @EventBusSubscriber(Dist.CLIENT)} class {@link ToolsClientRegistration} on both buses, which is what the base's
 *     {@code AutoSubscribers.registerClient()} did when Tools was bundled. It must happen before any client event is posted, which is why
 *     this cannot be a plain {@code ClientModInitializer}.</li>
 * </ul>
 */
public final class ToolsClientAddon implements Runnable {

    private static boolean constructed;

    static boolean hasRun() {
        return constructed;
    }

    @Override
    public void run() {
        if (constructed) {
            return;
        }
        constructed = true;
        new ToolsClient(new ModContainer(MekanismTools.MODID));
        NeoForge.EVENT_BUS.register(ToolsClientRegistration.class);
        CompatBootstrap.MOD_BUS.register(ToolsClientRegistration.class);
    }
}
