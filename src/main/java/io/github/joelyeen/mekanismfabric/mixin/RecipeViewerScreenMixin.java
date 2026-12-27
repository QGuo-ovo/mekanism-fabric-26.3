package io.github.joelyeen.mekanismfabric.mixin;

import mekanism.client.gui.GuiMekanism;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.jspecify.annotations.Nullable;

/**
 * Marks a Mekanism GUI before Minecraft removes it when a recipe viewer opens.
 * ScreenEvents.BEFORE_INIT runs too late: Minecraft has already called removed()
 * and closed the server-side container by then.
 */
@Mixin(Gui.class)
public abstract class RecipeViewerScreenMixin {

    @Inject(method = "setScreen(Lnet/minecraft/client/gui/screens/Screen;)V", at = @At("HEAD"))
    private void mekanism$prepareRecipeViewerTransition(Screen newScreen, CallbackInfo ci) {
        Screen previous = ((Gui) (Object) this).screen();
        if (previous instanceof GuiMekanism<?> gui && !gui.switchingToRecipeViewer && isRecipeViewerScreen(newScreen)) {
            gui.switchingToRecipeViewer = true;
        }
    }

    private static boolean isRecipeViewerScreen(@Nullable Screen screen) {
        if (screen == null) {
            return false;
        }
        if (screen.getClass().getName().startsWith("dev.emi.emi")) {
            return true;
        }
        return implementsJeiRecipesGui(screen.getClass());
    }

    private static boolean implementsJeiRecipesGui(Class<?> type) {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            if (current.getName().equals("mezz.jei.api.runtime.IRecipesGui")) {
                return true;
            }
            for (Class<?> iface : current.getInterfaces()) {
                if (implementsJeiRecipesGui(iface)) {
                    return true;
                }
            }
        }
        return false;
    }
}
