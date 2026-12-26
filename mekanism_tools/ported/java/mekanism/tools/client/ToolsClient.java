package mekanism.tools.client;

import mekanism.client.MekanismModDisplayInfo;
import mekanism.tools.common.MekanismTools;
import mekanism.tools.common.ToolsLang;
import io.github.joelyeen.mekanismfabric.compat.fml.Dist;
import io.github.joelyeen.mekanismfabric.compat.config.ModContainer;
import io.github.joelyeen.mekanismfabric.compat.fml.Mod;
import io.github.joelyeen.mekanismfabric.compat.client.gui.ConfigurationScreen;
import io.github.joelyeen.mekanismfabric.compat.client.gui.IConfigScreenFactory;
import io.github.joelyeen.mekanismfabric.compat.client.gui.modlist.ModDisplayInfo;

@Mod(value = MekanismTools.MODID, dist = Dist.CLIENT)
public class ToolsClient {

    public ToolsClient(ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        container.<ModDisplayInfo>registerExtensionPoint(ModDisplayInfo.class, () -> new MekanismModDisplayInfo(container, ToolsLang.MEKANISM_TOOLS));
    }
}