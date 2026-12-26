package mekanism.common.integration.computercraft;

import dan200.computercraft.api.lua.IArguments;
import dan200.computercraft.api.lua.ILuaContext;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.MethodResult;
import java.util.Locale;
import mekanism.common.integration.computer.BoundMethodHolder;
import mekanism.common.integration.computer.ComputerException;

public class CCMethodCaller extends BoundMethodHolder {

    public String[] getMethodNames() {
        return methodNames.get();
    }

    public MethodResult callMethod(ILuaContext context, int methodIdx, IArguments arguments) throws LuaException {
        String[] methodNames = this.getMethodNames();
        if (methodIdx >= methodNames.length) {
            throw new LuaException(String.format(Locale.ROOT, "Method index '%d' is out of bounds. This handler only has '%d' methods.", methodIdx, methodNames.length));
        }
        //validate arg counts match, types are checked at call time
        String methodName = methodNames[methodIdx];
        int argCount = arguments.count();
        BoundMethodData<?> methodToCall = findMethod(methodName, argCount);
        if (methodToCall == null) {
            throw new LuaException(String.format(Locale.ROOT, "Found %d arguments, expected %s", argCount, describeExpectedArgumentCounts(methodName)));
        }
        if (methodToCall.threadSafe()) {
            return callHandler(arguments, methodToCall);
        }
        arguments.escapes();
        return context.executeMainThreadTask(() -> callHandler(arguments, methodToCall).getResult());
    }

    private static MethodResult callHandler(IArguments arguments, BoundMethodData<?> methodToCall) throws LuaException {
        Object result;
        try {
            result = methodToCall.call(new CCComputerHelper(arguments));
        } catch (ComputerException ex) {
            if (ex.getCause() instanceof LuaException luaException) {
                throw luaException;
            }
            String message = ex.getMessage() == null ? ex.toString() : ex.getMessage();
            throw (LuaException) new LuaException(message).initCause(ex);
        } catch (RuntimeException ex) {
            //Unchecked failures inside a method must surface as a Lua error instead of aborting the whole computer
            String message = ex.getMessage() == null ? ex.toString() : ex.getMessage();
            throw (LuaException) new LuaException(message).initCause(ex);
        }
        return result instanceof MethodResult mr ? mr : MethodResult.of(result);
    }
}
