package mekanism.common.integration.computercraft;

import dan200.computercraft.api.lua.IArguments;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.MethodResult;
import java.util.Map;
import mekanism.common.integration.computer.BaseComputerHelper;
import mekanism.common.integration.computer.ComputerException;

public class CCComputerHelper extends BaseComputerHelper {

    private final IArguments arguments;

    public CCComputerHelper(IArguments arguments) {
        this.arguments = arguments;
    }

    @Override
    public <T extends Enum<T>> T getEnum(int param, Class<T> enumClazz) throws ComputerException {
        try {
            return arguments.getEnum(param, enumClazz);
        } catch (LuaException e) {
            throw new ComputerException(e);
        }
    }

    @Override
    public boolean getBoolean(int param) throws ComputerException {
        try {
            return arguments.getBoolean(param);
        } catch (LuaException e) {
            throw new ComputerException(e);
        }
    }

    @Override
    public byte getByte(int param) throws ComputerException {
        int value;
        try {
            value = arguments.getInt(param);
        } catch (LuaException e) {
            throw new ComputerException(e);
        }
        if (value < Byte.MIN_VALUE || value > Byte.MAX_VALUE) {
            throw new ComputerException("Value out of byte range: " + value);
        }
        return (byte) value;
    }

    @Override
    public short getShort(int param) throws ComputerException {
        int value;
        try {
            value = arguments.getInt(param);
        } catch (LuaException e) {
            throw new ComputerException(e);
        }
        if (value < Short.MIN_VALUE || value > Short.MAX_VALUE) {
            throw new ComputerException("Value out of short range: " + value);
        }
        return (short) value;
    }

    @Override
    public int getInt(int param) throws ComputerException {
        try {
            return arguments.getInt(param);
        } catch (LuaException e) {
            throw new ComputerException(e);
        }
    }

    @Override
    public long getLong(int param) throws ComputerException {
        try {
            return arguments.getLong(param);
        } catch (LuaException e) {
            throw new ComputerException(e);
        }
    }

    @Override
    public char getChar(int param) throws ComputerException {
        String value;
        try {
            value = arguments.getString(param);
        } catch (LuaException e) {
            throw new ComputerException(e);
        }
        if (value.isEmpty()) {
            throw new ComputerException("Expected non-empty string at index " + param);
        }
        return value.charAt(0);
    }

    @Override
    public float getFloat(int param) throws ComputerException {
        double value;
        try {
            value = arguments.getFiniteDouble(param);
        } catch (LuaException e) {
            throw new ComputerException(e);
        }
        float result = (float) value;
        if (!Float.isFinite(result)) {
            throw new ComputerException("Value out of float range: " + value);
        }
        return result;
    }

    @Override
    public double getDouble(int param) throws ComputerException {
        try {
            return arguments.getDouble(param);
        } catch (LuaException e) {
            throw new ComputerException(e);
        }
    }

    @Override
    public Map<?, ?> getMap(int param) throws ComputerException {
        try {
            return arguments.getTable(param);
        } catch (LuaException e) {
            throw new ComputerException(e);
        }
    }

    @Override
    public String getString(int param) throws ComputerException {
        try {
            return arguments.getString(param);
        } catch (LuaException e) {
            throw new ComputerException(e);
        }
    }

    @Override
    public Object voidResult() {
        return MethodResult.of();
    }

    /*
    @Override
    public <FILTER extends IFilter<FILTER>> @Nullable FILTER getFilter(int param, Class<FILTER> expectedType) throws ComputerException {
        Object value;
        try {
            value = arguments.get(param);
        } catch (LuaException e) {
            throw new ComputerException(e);
        }
        if (value instanceof CCFilterWrapper<?> filterWrapper) {
            return filterWrapper.getAs(expectedType);
        }
        return super.getFilter(param, expectedType);
    }

    @Override
    public Object convert(@Nullable MinerFilter<?> minerFilter) {
        return minerFilter != null ? new CCFilterWrapper<>(minerFilter) : null;
    }

    @Override
    public Object convert(@Nullable SorterFilter<?> sorterFilter) {
        return sorterFilter != null ? new CCFilterWrapper<>(sorterFilter) : null;
    }

    @Override
    public Object convert(@Nullable QIOFilter<?> qioFilter) {
        return qioFilter != null ? new CCFilterWrapper<>(qioFilter) : null;
    }

    @Override
    public Object convert(@Nullable OredictionificatorFilter<?, ?, ?> filter) {
        return filter != null ? new CCFilterWrapper<>(filter) : null;
    }*/
}
