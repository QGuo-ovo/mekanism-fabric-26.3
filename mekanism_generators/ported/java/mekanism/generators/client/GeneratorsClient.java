package mekanism.generators.client;

import mekanism.client.MekanismModDisplayInfo;
import mekanism.generators.common.GeneratorsLang;
import mekanism.generators.common.MekanismGenerators;
import io.github.joelyeen.mekanismfabric.compat.fml.Dist;
import io.github.joelyeen.mekanismfabric.compat.config.ModContainer;
import io.github.joelyeen.mekanismfabric.compat.fml.Mod;
import io.github.joelyeen.mekanismfabric.compat.client.gui.ConfigurationScreen;
import io.github.joelyeen.mekanismfabric.compat.client.gui.IConfigScreenFactory;
import io.github.joelyeen.mekanismfabric.compat.client.gui.modlist.ModDisplayInfo;

@Mod(value = MekanismGenerators.MODID, dist = Dist.CLIENT)
public class GeneratorsClient {

    public GeneratorsClient(ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        container.<ModDisplayInfo>registerExtensionPoint(ModDisplayInfo.class, () -> new MekanismModDisplayInfo(container, GeneratorsLang.MEKANISM_GENERATORS));
    }
}