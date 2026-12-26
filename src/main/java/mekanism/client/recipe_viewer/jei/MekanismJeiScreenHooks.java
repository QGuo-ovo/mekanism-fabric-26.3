package mekanism.client.recipe_viewer.jei;

import java.util.concurrent.atomic.AtomicBoolean;
import mekanism.client.gui.GuiMekanism;
import mezz.jei.api.runtime.IRecipesGui;
import net.fabricmc.api.EnvType;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.Screen;
import org.jspecify.annotations.Nullable;

public class MekanismJeiScreenHooks {

    private static final AtomicBoolean REGISTERED = new AtomicBoolean(false);
    @Nullable
    private static Screen lastScreen;

    public static void init() {
        if (FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT && REGISTERED.compareAndSet(false, true)) {
            ScreenEvents.BEFORE_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
                //BEFORE_INIT is fired from Screen.init after Gui.setScreen has already replaced gui.screen(),
                // so track the previously initialized screen explicitly to detect GUI -> recipe viewer transitions
                Screen previous = lastScreen;
                lastScreen = screen;
                if (previous != null && previous != screen && previous instanceof GuiMekanism<?> gui && screen instanceof IRecipesGui) {
                    gui.switchingToRecipeViewer = true;
                }
            });
        }
    }
}
