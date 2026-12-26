package mekanism.tools.client;

import mekanism.client.render.RenderPropertiesProvider;
import mekanism.tools.client.render.GlowArmor;
import mekanism.tools.client.render.item.RenderMekanismShieldItem.UnbakedShield;
import mekanism.tools.common.MekanismTools;
import mekanism.tools.common.registries.ToolsItems;
import io.github.joelyeen.mekanismfabric.compat.fml.Dist;
import io.github.joelyeen.mekanismfabric.compat.bus.SubscribeEvent;
import io.github.joelyeen.mekanismfabric.compat.bus.EventBusSubscriber;
import io.github.joelyeen.mekanismfabric.compat.client.event.RegisterSpecialModelRendererEvent;
import io.github.joelyeen.mekanismfabric.compat.client.extensions.common.RegisterClientExtensionsEvent;

@EventBusSubscriber(modid = MekanismTools.MODID, value = Dist.CLIENT)
public class ToolsClientRegistration {

    private ToolsClientRegistration() {
    }

    @SubscribeEvent
    public static void registerClientExtensions(RegisterClientExtensionsEvent event) {
        //Register the full-bright armor renderer via the base mod's ISpecialGear hook (IClientItemExtensions has no getHumanoidArmorModel on Fabric)
        RenderPropertiesProvider.MekCustomArmorRenderProperties glowArmor = new RenderPropertiesProvider.MekCustomArmorRenderProperties(new GlowArmor());
        ToolsItems.REFINED_GLOWSTONE_ARMOR.forEachHumanoid(item -> event.registerItem(glowArmor, item));
    }

    @SubscribeEvent
    public static void registerSpecialRenderer(RegisterSpecialModelRendererEvent event) {
        event.register(UnbakedShield.ID, UnbakedShield.MAP_CODEC);
    }
}
