package mekanism.common.integration.computercraft;

import dan200.computercraft.api.lua.IComputerSystem;
import dan200.computercraft.api.lua.IDynamicLuaObject;
import dan200.computercraft.api.lua.ILuaAPI;
import dan200.computercraft.api.lua.ILuaAPIFactory;
import mekanism.common.integration.computer.FactoryRegistry;
import org.jspecify.annotations.Nullable;

/// Registers a CC Api handler. Static classes only for now.
public class CCApiObject extends CCMethodCaller implements IDynamicLuaObject, ILuaAPI {

    public static ILuaAPIFactory create(Class<?> source, String... apiNames) {
        return new Factory(source, apiNames);
    }

    private final String[] apiNames;

    private CCApiObject(String[] apiNames) {
        this.apiNames = apiNames;
    }

    @Override
    public String[] getNames() {
        return apiNames;
    }

    private static class Factory implements ILuaAPIFactory {

        private final Class<?> source;
        private final String[] apiNames;
        @Nullable
        private volatile CCApiObject instance;

        Factory(Class<?> source, String[] apiNames) {
            this.source = source;
            this.apiNames = apiNames;
        }

        @Nullable
        @Override
        public ILuaAPI create(IComputerSystem computer) {
            CCApiObject result = instance;
            if (result == null) {
                synchronized (this) {
                    result = instance;
                    if (result == null) {
                        result = new CCApiObject(apiNames);
                        FactoryRegistry.bindTo(result, null, source);
                        instance = result;
                    }
                }
            }
            return result;
        }
    }
}
