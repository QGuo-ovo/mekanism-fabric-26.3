package mekanism.client.recipe_viewer.emi;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import mekanism.client.gui.GuiMekanism;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.screens.Screen;
import org.jspecify.annotations.Nullable;

public class MekanismEmiScreenHooks {

    private static final Map<Class<?>, Boolean> EMI_SCREENS = new ConcurrentHashMap<>();
    private static boolean initialized = false;

    private MekanismEmiScreenHooks() {
    }

    public static void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        ScreenEvents.BEFORE_INIT.register((client, newScreen, scaledWidth, scaledHeight) -> {
            //If it is an Emi recipe screen, mark our current Mekanism screen that we are switching to EMI
            // (https://github.com/emilyploszaj/emi/issues/481)
            if (client.gui.screen() instanceof GuiMekanism<?> screen && !screen.switchingToRecipeViewer && isEmiScreen(newScreen)) {
                screen.switchingToRecipeViewer = true;
            }
        });
    }

    private static boolean isEmiScreen(@Nullable Screen newScreen) {
        return newScreen != null && EMI_SCREENS.computeIfAbsent(newScreen.getClass(), cl -> cl.getName().startsWith("dev.emi.emi"));
    }
}
