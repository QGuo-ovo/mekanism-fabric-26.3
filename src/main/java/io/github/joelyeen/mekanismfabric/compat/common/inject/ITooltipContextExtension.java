package io.github.joelyeen.mekanismfabric.compat.common.inject;

import java.lang.reflect.Field;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/** Extension methods on {@code Item.TooltipContext}. */
public interface ITooltipContextExtension {

    @Nullable
    default Level level() {
        Item.TooltipContext self = (Item.TooltipContext) this;
        if (self.registries() instanceof Level direct) {
            return direct;
        }
        // TooltipContext.of(Level) is an anonymous class capturing val$level
        Class<?> cls = self.getClass();
        while (cls != null && cls != Object.class) {
            try {
                Field field = cls.getDeclaredField("val$level");
                field.setAccessible(true);
                Object value = field.get(self);
                return value instanceof Level lvl ? lvl : null;
            } catch (NoSuchFieldException e) {
                cls = cls.getSuperclass();
            } catch (ReflectiveOperationException | RuntimeException e) {
                return null;
            }
        }
        return null;
    }
}
