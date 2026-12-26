package io.github.joelyeen.mekanismgenerators.client;

import io.github.joelyeen.mekanismfabric.compat.NeoForge;
import io.github.joelyeen.mekanismfabric.compat.config.ModContainer;
import io.github.joelyeen.mekanismfabric.compat.registry.CompatBootstrap;
import mekanism.generators.client.GeneratorsClient;
import mekanism.generators.client.GeneratorsClientRegistration;
import mekanism.generators.common.MekanismGenerators;

/**
 * Entrypoint {@code mekanism_addon_client}, invoked by the base mod's {@code MekanismClient#onInitializeClient} before {@code ClientBootstrap.init()}.
 * <ul>
 *     <li>Equivalent of the {@code @Mod(value = "mekanismgenerators", dist = Dist.CLIENT)} class: {@link GeneratorsClient} only stores the config screen
 *     and mod display info extension points.</li>
 *     <li>Registers the {@code @EventBusSubscriber(Dist.CLIENT)} class {@link GeneratorsClientRegistration} on both buses, which is what the base's
 *     {@code AutoSubscribers.registerClient()} did when the generators were bundled. It must happen before any client event is posted, which is why
 *     this cannot be a plain {@code ClientModInitializer}.</li>
 * </ul>
 */
public final class GeneratorsClientAddon implements Runnable {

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
        new GeneratorsClient(new ModContainer(MekanismGenerators.MODID));
        //Root model transform of the advanced solar generator (not supported by vanilla), must be registered before the first model reload
        ModelYOffsetFix.init();
        NeoForge.EVENT_BUS.register(GeneratorsClientRegistration.class);
        CompatBootstrap.MOD_BUS.register(GeneratorsClientRegistration.class);
    }
}
