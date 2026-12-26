package mekanism.client.recipe_viewer.emi;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import mekanism.client.gui.GuiMekanism;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.screens.Screen;
import org.jspecify.annotations.Nullable;

public class MekanismEmiScreenHooks {

    private static final Map<Class<?>, Boolean> EMI_SCREENS = new ConcurrentHashMap<>();
    private static boolean initialized = false;
    @Nullable
    private static WeakReference<Screen> lastScreen;

    private MekanismEmiScreenHooks() {
    }

    public static void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        ScreenEvents.BEFORE_INIT.register((client, newScreen, scaledWidth, scaledHeight) -> {
            //BEFORE_INIT is fired from Screen.init after Minecraft.setScreen has already replaced gui.screen(),
            // so track the previously initialized screen weakly to detect GUI -> EMI recipe viewer transitions
            Screen previous = lastScreen == null ? null : lastScreen.get();
            lastScreen = new WeakReference<>(newScreen);
            if (previous != null && previous != newScreen && previous instanceof GuiMekanism<?> screen
                  && !screen.switchingToRecipeViewer && isEmiScreen(newScreen)) {
                //If we are switching from a Mekanism GUI to an EMI recipe screen, mark the GUI so it doesn't close its container
                // (https://github.com/emilyploszaj/emi/issues/481)
                screen.switchingToRecipeViewer = true;
            }
        });
    }

    private static boolean isEmiScreen(@Nullable Screen newScreen) {
        return newScreen != null && EMI_SCREENS.computeIfAbsent(newScreen.getClass(), cl -> cl.getName().startsWith("dev.emi.emi"));
    }
}
