package mekanism.common.integration.computer;

import com.mojang.datafixers.util.Either;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.GenericArrayType;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Parameter;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.lang.reflect.WildcardType;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import mekanism.common.content.filter.IFilter;
import mekanism.common.integration.computer.annotation.ComputerMethod;
import mekanism.common.integration.computer.annotation.SyntheticComputerMethod;
import mekanism.common.integration.computer.annotation.WrappingComputerMethod;
import mekanism.common.integration.computer.annotation.WrappingComputerMethod.WrappingComputerMethodHelp;
import mekanism.common.integration.computer.annotation.WrappingComputerMethod.WrappingComputerMethodIndex;
import org.jspecify.annotations.Nullable;

/// Reflection based equivalent of the `ComputerMethodFactory` subclasses that the upstream annotation processor generates.
///
/// The constructor inspects the annotations on the target class and registers the same [MethodData] entries the generated factory would contain. Arguments are read from
/// the [BaseComputerHelper] and results are converted with [BaseComputerHelper] in exactly the same way as the generated code.
public class ReflectiveComputerMethodFactory<T> extends ComputerMethodFactory<T> {

    private static final Object[] NO_ARGS = new Object[0];
    private static final Class<?>[] NO_CLASSES = new Class<?>[0];

    public ReflectiveComputerMethodFactory(Class<T> type) {
        for (Method method : type.getDeclaredMethods()) {
            if (method.isSynthetic() || method.isBridge()) {
                continue;
            }
            ComputerMethod computerMethod = method.getAnnotation(ComputerMethod.class);
            if (computerMethod != null) {
                registerComputerMethod(method, computerMethod, type);
            }
            WrappingComputerMethod wrappingComputerMethod = method.getAnnotation(WrappingComputerMethod.class);
            if (wrappingComputerMethod != null) {
                registerWrappingMethod(method, wrappingComputerMethod, type);
            }
        }
        for (Field field : type.getDeclaredFields()) {
            if (field.isSynthetic()) {
                continue;
            }
            SyntheticComputerMethod syntheticComputerMethod = field.getAnnotation(SyntheticComputerMethod.class);
            if (syntheticComputerMethod != null) {
                registerSyntheticField(field, syntheticComputerMethod, type);
            }
            WrappingComputerMethod wrappingComputerMethod = field.getAnnotation(WrappingComputerMethod.class);
            if (wrappingComputerMethod != null) {
                registerWrappingField(field, wrappingComputerMethod, type);
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------------------------------------------------
    // Registration
    // ---------------------------------------------------------------------------------------------------------------------------------------------------------

    private void registerComputerMethod(Method method, ComputerMethod annotation, Class<?> owner) {
        boolean isStatic = Modifier.isStatic(method.getModifiers());
        MethodHandle handle = unreflect(method);
        Class<?>[] paramTypes = method.getParameterTypes();
        ArgReader[] argReaders = createArgReaders(paramTypes);
        ReturnConverter returnConverter = createReturnConverter(method.getGenericReturnType());
        String exposedName = annotation.nameOverride().isBlank() ? method.getName() : annotation.nameOverride();
        MethodData.Builder<T> builder = MethodData.builder(exposedName, (subject, helper) -> {
            Object[] args = readArguments(argReaders, helper);
            Object result = invokeTarget(handle, isStatic, subject, args);
            return returnConverter.convert(helper, result);
        });
        builder.restriction(annotation.restriction());
        builder.requiredMods(annotation.requiredMods());
        if (annotation.threadSafe()) {
            builder.threadSafe();
        }
        if (annotation.requiresPublicSecurity()) {
            builder.requiresPublicSecurity();
        }
        String description = blankToNull(annotation.methodDescription());
        if (description != null) {
            builder.methodDescription(description);
        }
        builder.arguments(parameterNames(method), paramTypes);
        applyReturnMetadata(builder, method.getReturnType(), method.getGenericReturnType(), annotation.possibleReturns());
        register(builder);
    }

    private void registerSyntheticField(Field field, SyntheticComputerMethod annotation, Class<?> owner) {
        boolean isStatic = Modifier.isStatic(field.getModifiers());
        boolean isPrivate = Modifier.isPrivate(field.getModifiers());
        Class<?> fieldType = field.getType();
        MethodHandles.Lookup lookup = lookupFor(owner);
        MethodHandle getterHandle;
        try {
            getterHandle = lookup.unreflectGetter(field);
        } catch (IllegalAccessException ex) {
            throw new IllegalStateException("Unable to access field " + field, ex);
        }
        String getterName = blankToNull(annotation.getter());
        if (getterName != null) {
            ReturnConverter getterConverter = createReturnConverter(field.getGenericType());
            MethodData.Builder<T> builder = MethodData.builder(getterName, (subject, helper) -> {
                Object value = invokeFieldGetter(getterHandle, isStatic, subject);
                return getterConverter.convert(helper, value);
            });
            builder.restriction(annotation.restriction());
            builder.requiredMods(annotation.requiredMods());
            if (annotation.threadSafeGetter()) {
                builder.threadSafe();
            }
            String description = blankToNull(annotation.getterDescription());
            if (description != null) {
                builder.methodDescription(description);
            }
            applyReturnMetadata(builder, fieldType, field.getGenericType(), NO_CLASSES);
            register(builder);
        }
        String setterName = blankToNull(annotation.setter());
        if (setterName != null) {
            if (isPrivate) {
                //Matches the upstream annotation processor, which refuses to generate a setter for private fields
                throw new IllegalStateException("@SyntheticComputerMethod setter is not supported for private field " + field);
            }
            MethodHandle setterHandle;
            try {
                setterHandle = lookup.unreflectSetter(field);
            } catch (IllegalAccessException ex) {
                throw new IllegalStateException("Unable to access field " + field, ex);
            }
            ArgReader valueReader = createArgReader(fieldType, 0);
            MethodData.Builder<T> builder = MethodData.builder(setterName, (subject, helper) -> {
                Object value = valueReader.read(helper);
                invokeFieldSetter(setterHandle, isStatic, subject, value);
                return helper.voidResult();
            });
            builder.restriction(annotation.restriction());
            builder.requiredMods(annotation.requiredMods());
            if (annotation.threadSafeSetter()) {
                builder.threadSafe();
            }
            String description = blankToNull(annotation.setterDescription());
            if (description != null) {
                builder.methodDescription(description);
            }
            builder.arguments(new String[]{"value"}, new Class<?>[]{fieldType});
            applyReturnMetadata(builder, void.class, void.class, NO_CLASSES);
            register(builder);
        }
        if (getterName == null && setterName == null) {
            throw new IllegalStateException("@SyntheticComputerMethod has neither a getter nor a setter on field " + field);
        }
    }

    private void registerWrappingField(Field field, WrappingComputerMethod annotation, Class<?> owner) {
        boolean isStatic = Modifier.isStatic(field.getModifiers());
        MethodHandle getterHandle;
        try {
            getterHandle = lookupFor(owner).unreflectGetter(field);
        } catch (IllegalAccessException ex) {
            throw new IllegalStateException("Unable to access field " + field, ex);
        }
        List<WrapperMethod> wrappers = resolveWrappers(annotation);
        String[] methodNames = annotation.methodNames();
        for (int i = 0; i < wrappers.size(); i++) {
            WrapperMethod wrapper = wrappers.get(i);
            String exposedName = methodNames[i];
            MethodData.Builder<T> builder = MethodData.builder(exposedName, (subject, helper) -> {
                Object target = invokeFieldGetter(getterHandle, isStatic, subject);
                Object result = invokeWrapper(wrapper.handle(), target);
                return wrapper.returnConverter().convert(helper, result);
            });
            applyWrappingMetadata(builder, annotation, wrapper, NO_STRINGS, NO_CLASSES);
            register(builder);
        }
    }

    private void registerWrappingMethod(Method method, WrappingComputerMethod annotation, Class<?> owner) {
        boolean isStatic = Modifier.isStatic(method.getModifiers());
        MethodHandle handle = unreflect(method);
        Class<?>[] paramTypes = method.getParameterTypes();
        ArgReader[] argReaders = createArgReaders(paramTypes);
        String[] argumentNames = parameterNames(method);
        List<WrapperMethod> wrappers = resolveWrappers(annotation);
        String[] methodNames = annotation.methodNames();
        for (int i = 0; i < wrappers.size(); i++) {
            WrapperMethod wrapper = wrappers.get(i);
            String exposedName = methodNames[i];
            MethodData.Builder<T> builder = MethodData.builder(exposedName, (subject, helper) -> {
                Object[] args = readArguments(argReaders, helper);
                Object target = invokeTarget(handle, isStatic, subject, args);
                Object result = invokeWrapper(wrapper.handle(), target);
                return wrapper.returnConverter().convert(helper, result);
            });
            applyWrappingMetadata(builder, annotation, wrapper, argumentNames, paramTypes);
            register(builder);
        }
    }

    private void applyWrappingMetadata(MethodData.Builder<T> builder, WrappingComputerMethod annotation, WrapperMethod wrapper, String[] argumentNames, Class<?>[] paramTypes) {
        builder.restriction(annotation.restriction());
        builder.requiredMods(annotation.requiredMods());
        if (annotation.threadSafe()) {
            builder.threadSafe();
        }
        String description = wrappingDescription(annotation, wrapper.method());
        if (description != null && !description.isBlank()) {
            builder.methodDescription(description);
        }
        builder.arguments(argumentNames, paramTypes);
        applyReturnMetadata(builder, wrapper.method().getReturnType(), wrapper.method().getGenericReturnType(), NO_CLASSES);
    }

    private void applyReturnMetadata(MethodData.Builder<T> builder, Class<?> rawReturnType, Type genericReturnType, Class<?>[] possibleReturns) {
        if (rawReturnType != void.class) {
            builder.returnType(rawReturnType);
        }
        if (isCollectionType(rawReturnType) || Map.class.isAssignableFrom(rawReturnType) || Either.class.isAssignableFrom(rawReturnType)) {
            if (genericReturnType instanceof ParameterizedType parameterizedType) {
                Type[] typeArguments = parameterizedType.getActualTypeArguments();
                Class<?>[] extra = new Class<?>[typeArguments.length];
                for (int i = 0; i < typeArguments.length; i++) {
                    extra[i] = erase(typeArguments[i]);
                }
                builder.returnExtra(extra);
            } else {
                throw new IllegalStateException("Raw generic return type " + rawReturnType.getName() + " is not supported for computer methods");
            }
        } else if (Convertable.class.isAssignableFrom(rawReturnType) && possibleReturns.length > 0) {
            builder.returnExtra(possibleReturns);
        }
    }

    private static boolean isCollectionType(Class<?> type) {
        return Collection.class.isAssignableFrom(type);
    }

    // ---------------------------------------------------------------------------------------------------------------------------------------------------------
    // Wrapper helpers
    // ---------------------------------------------------------------------------------------------------------------------------------------------------------

    private record WrapperMethod(Method method, MethodHandle handle, ReturnConverter returnConverter) {
    }

    private static List<WrapperMethod> resolveWrappers(WrappingComputerMethod annotation) {
        Class<? extends SpecialComputerMethodWrapper> wrapperClass = annotation.wrapper();
        String[] methodNames = annotation.methodNames();
        List<Method> methods = new ArrayList<>();
        for (Method method : wrapperClass.getDeclaredMethods()) {
            if (method.isSynthetic() || method.isBridge()) {
                continue;
            }
            int modifiers = method.getModifiers();
            if (Modifier.isPublic(modifiers) && Modifier.isStatic(modifiers)) {
                methods.add(method);
            }
        }
        boolean anyIndexed = methods.stream().anyMatch(method -> method.isAnnotationPresent(WrappingComputerMethodIndex.class));
        if (anyIndexed) {
            methods.sort(Comparator.comparingInt(method -> {
                WrappingComputerMethodIndex index = method.getAnnotation(WrappingComputerMethodIndex.class);
                return index == null ? Integer.MAX_VALUE : index.value();
            }));
        }
        if (methods.size() != methodNames.length) {
            throw new IllegalStateException("Mismatched methodName count for wrapper " + wrapperClass.getName() + ": expected " + methods.size() + " but found " + methodNames.length);
        }
        List<WrapperMethod> wrappers = new ArrayList<>(methods.size());
        for (Method method : methods) {
            wrappers.add(new WrapperMethod(method, unreflect(method), createReturnConverter(method.getGenericReturnType())));
        }
        return wrappers;
    }

    @Nullable
    private static String wrappingDescription(WrappingComputerMethod annotation, Method wrapperMethod) {
        String placeholder = blankToNull(annotation.docPlaceholder());
        if (placeholder == null) {
            return null;
        }
        WrappingComputerMethodHelp help = wrapperMethod.getAnnotation(WrappingComputerMethodHelp.class);
        if (help == null) {
            return null;
        }
        String template = help.value();
        if (template == null || template.isBlank()) {
            return null;
        }
        return String.format(Locale.ROOT, template, placeholder);
    }

    // ---------------------------------------------------------------------------------------------------------------------------------------------------------
    // Reflection / method handle helpers
    // ---------------------------------------------------------------------------------------------------------------------------------------------------------

    private static MethodHandles.Lookup lookupFor(Class<?> declaringClass) {
        try {
            return MethodHandles.privateLookupIn(declaringClass, MethodHandles.lookup());
        } catch (IllegalAccessException ex) {
            throw new IllegalStateException("Unable to obtain a method handle lookup for " + declaringClass.getName(), ex);
        }
    }

    private static MethodHandle unreflect(Method method) {
        try {
            return lookupFor(method.getDeclaringClass()).unreflect(method);
        } catch (IllegalAccessException ex) {
            throw new IllegalStateException("Unable to access computer method " + method, ex);
        }
    }

    private static String[] parameterNames(Method method) {
        Parameter[] parameters = method.getParameters();
        String[] names = new String[parameters.length];
        for (int i = 0; i < parameters.length; i++) {
            String name = parameters[i].getName();
            names[i] = name == null || name.isEmpty() ? "arg" + i : name;
        }
        return names;
    }

    @Nullable
    private static String blankToNull(@Nullable String value) {
        return value == null || value.isBlank() ? null : value;
    }

    @FunctionalInterface
    private interface ArgReader {

        Object read(BaseComputerHelper helper) throws ComputerException;
    }

    private static ArgReader[] createArgReaders(Class<?>[] types) {
        if (types.length == 0) {
            return new ArgReader[0];
        }
        ArgReader[] readers = new ArgReader[types.length];
        for (int i = 0; i < types.length; i++) {
            readers[i] = createArgReader(types[i], i);
        }
        return readers;
    }

    private static Object[] readArguments(ArgReader[] readers, BaseComputerHelper helper) throws ComputerException {
        if (readers.length == 0) {
            return NO_ARGS;
        }
        Object[] args = new Object[readers.length];
        for (int i = 0; i < readers.length; i++) {
            args[i] = readers[i].read(helper);
        }
        return args;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static ArgReader createArgReader(Class<?> type, int index) {
        if (type.isPrimitive()) {
            if (type == boolean.class) {
                return helper -> helper.getBoolean(index);
            } else if (type == byte.class) {
                return helper -> helper.getByte(index);
            } else if (type == short.class) {
                return helper -> helper.getShort(index);
            } else if (type == int.class) {
                return helper -> helper.getInt(index);
            } else if (type == long.class) {
                return helper -> helper.getLong(index);
            } else if (type == char.class) {
                return helper -> helper.getChar(index);
            } else if (type == float.class) {
                return helper -> helper.getFloat(index);
            } else if (type == double.class) {
                return helper -> helper.getDouble(index);
            }
            throw new IllegalStateException("Unsupported primitive computer method argument type: " + type.getName());
        }
        if (type.isEnum()) {
            return helper -> helper.getEnum(index, (Class) type);
        }
        if (IFilter.class.isAssignableFrom(type)) {
            return helper -> helper.getFilter(index, (Class) type);
        }
        //Everything else follows the BaseComputerHelper naming convention: get<SimpleName>(int)
        String getterName = "get" + type.getSimpleName();
        MethodHandle getter = findHelperGetter(getterName, type);
        return helper -> invokeHelperGetter(getter, helper, index);
    }

    private static MethodHandle findHelperGetter(String getterName, Class<?> argumentType) {
        for (Method method : BaseComputerHelper.class.getMethods()) {
            if (method.getName().equals(getterName) && method.getParameterCount() == 1 && method.getParameterTypes()[0] == int.class) {
                try {
                    return MethodHandles.publicLookup().unreflect(method);
                } catch (IllegalAccessException ex) {
                    throw new IllegalStateException("Unable to access BaseComputerHelper." + getterName, ex);
                }
            }
        }
        throw new IllegalStateException("Unsupported computer method argument type " + argumentType.getName() + ": BaseComputerHelper has no '" + getterName + "(int)' method");
    }

    private static Object invokeHelperGetter(MethodHandle getter, BaseComputerHelper helper, int index) throws ComputerException {
        try {
            return getter.invoke(helper, index);
        } catch (ComputerException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw ex;
        } catch (Error err) {
            throw err;
        } catch (Throwable t) {
            throw new RuntimeException(t);
        }
    }

    private static Object invokeTarget(MethodHandle handle, boolean isStatic, @Nullable Object subject, Object[] args) throws ComputerException {
        try {
            MethodHandle target = isStatic ? handle : handle.bindTo(subject);
            return target.invokeWithArguments(args);
        } catch (ComputerException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw ex;
        } catch (Error err) {
            throw err;
        } catch (Throwable t) {
            throw new RuntimeException(t);
        }
    }

    private static Object invokeWrapper(MethodHandle handle, @Nullable Object target) throws ComputerException {
        try {
            return handle.invokeWithArguments(target);
        } catch (ComputerException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw ex;
        } catch (Error err) {
            throw err;
        } catch (Throwable t) {
            throw new RuntimeException(t);
        }
    }

    private static Object invokeFieldGetter(MethodHandle getter, boolean isStatic, @Nullable Object subject) {
        try {
            return isStatic ? getter.invokeWithArguments() : getter.invokeWithArguments(subject);
        } catch (RuntimeException ex) {
            throw ex;
        } catch (Error err) {
            throw err;
        } catch (Throwable t) {
            throw new RuntimeException(t);
        }
    }

    private static void invokeFieldSetter(MethodHandle setter, boolean isStatic, @Nullable Object subject, @Nullable Object value) {
        try {
            if (isStatic) {
                setter.invokeWithArguments(value);
            } else {
                setter.invokeWithArguments(subject, value);
            }
        } catch (RuntimeException ex) {
            throw ex;
        } catch (Error err) {
            throw err;
        } catch (Throwable t) {
            throw new RuntimeException(t);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------------------------------------------------
    // Return value conversion (mirrors the branches of ComputerHandlerBuilder#convertValueToReturn)
    // ---------------------------------------------------------------------------------------------------------------------------------------------------------

    @FunctionalInterface
    private interface ReturnConverter {

        Object convert(BaseComputerHelper helper, @Nullable Object value);
    }

    private static ReturnConverter createReturnConverter(Type declaredType) {
        Class<?> rawType = rawClass(declaredType);
        if (rawType == void.class) {
            return (helper, value) -> helper.voidResult();
        }
        if (isCollectionType(rawType)) {
            ReturnConverter elementConverter = createReturnConverter(typeArgument(declaredType, 0));
            return (helper, value) -> helper.convert(asCollection(value), element -> elementConverter.convert(helper, element));
        }
        if (Map.class.isAssignableFrom(rawType)) {
            ReturnConverter keyConverter = createReturnConverter(typeArgument(declaredType, 0));
            ReturnConverter valueConverter = createReturnConverter(typeArgument(declaredType, 1));
            return (helper, value) -> helper.convert(asMap(value), key -> keyConverter.convert(helper, key), element -> valueConverter.convert(helper, element));
        }
        if (Either.class.isAssignableFrom(rawType)) {
            ReturnConverter leftConverter = createReturnConverter(typeArgument(declaredType, 0));
            ReturnConverter rightConverter = createReturnConverter(typeArgument(declaredType, 1));
            return (helper, value) -> value == null ? null : asEither(value).map(left -> leftConverter.convert(helper, left), right -> rightConverter.convert(helper, right));
        }
        if (Convertable.class.isAssignableFrom(rawType)) {
            return (helper, value) -> helper.convert((Convertable<?>) value);
        }
        Optional<ConvertInvoker> staticInvoker = ConvertInvokers.find(rawType);
        if (staticInvoker.isPresent()) {
            ConvertInvoker invoker = staticInvoker.get();
            return (helper, value) -> invoker.convert(helper, value);
        }
        //Fallback for erased type variables (for example FILTER clone()) and raw types: resolve the convert overload from the runtime type
        return (helper, value) -> {
            if (value == null) {
                return null;
            }
            ConvertInvoker invoker = ConvertInvokers.find(value.getClass())
                  .orElseThrow(() -> new IllegalArgumentException("No BaseComputerHelper.convert overload available for " + value.getClass().getName()));
            return invoker.convert(helper, value);
        };
    }

    @SuppressWarnings("unchecked")
    private static Collection<Object> asCollection(@Nullable Object value) {
        return (Collection<Object>) value;
    }

    @SuppressWarnings("unchecked")
    private static Map<Object, Object> asMap(@Nullable Object value) {
        return (Map<Object, Object>) value;
    }

    @SuppressWarnings("unchecked")
    private static Either<Object, Object> asEither(Object value) {
        return (Either<Object, Object>) value;
    }

    @Nullable
    private static Type typeArgument(Type declaredType, int index) {
        if (declaredType instanceof ParameterizedType parameterizedType) {
            Type[] typeArguments = parameterizedType.getActualTypeArguments();
            if (index < typeArguments.length) {
                return typeArguments[index];
            }
        }
        return Object.class;
    }

    private static Class<?> rawClass(Type type) {
        if (type instanceof Class<?> clazz) {
            return clazz;
        } else if (type instanceof ParameterizedType parameterizedType && parameterizedType.getRawType() instanceof Class<?> clazz) {
            return clazz;
        } else if (type instanceof WildcardType wildcardType) {
            return rawClass(wildcardType.getUpperBounds()[0]);
        } else if (type instanceof TypeVariable<?> typeVariable) {
            return rawClass(typeVariable.getBounds()[0]);
        } else if (type instanceof GenericArrayType genericArrayType) {
            return Array.newInstance(rawClass(genericArrayType.getGenericComponentType()), 0).getClass();
        }
        return Object.class;
    }

    private static Class<?> erase(Type type) {
        if (type instanceof Class<?> clazz) {
            return clazz;
        } else if (type instanceof ParameterizedType parameterizedType && parameterizedType.getRawType() instanceof Class<?> clazz) {
            return clazz;
        } else if (type instanceof WildcardType wildcardType) {
            return erase(wildcardType.getUpperBounds()[0]);
        } else if (type instanceof TypeVariable<?> typeVariable) {
            return erase(typeVariable.getBounds()[0]);
        } else if (type instanceof GenericArrayType genericArrayType) {
            return Array.newInstance(erase(genericArrayType.getGenericComponentType()), 0).getClass();
        }
        return Object.class;
    }

    private record ConvertInvoker(Class<?> parameterType, MethodHandle handle) {

        Object convert(BaseComputerHelper helper, @Nullable Object value) {
            try {
                return handle.invoke(helper, value);
            } catch (RuntimeException ex) {
                throw ex;
            } catch (Error err) {
                throw err;
            } catch (Throwable t) {
                throw new RuntimeException(t);
            }
        }
    }

    /// Resolves a one argument `BaseComputerHelper.convert(...)` overload for a static value type the same way javac overload resolution would for the generated code.
    private static final class ConvertInvokers {

        private static final String CONVERT = "convert";
        private static final Map<Class<?>, Optional<ConvertInvoker>> CACHE = new ConcurrentHashMap<>();
        private static final List<ConvertInvoker> INVOKERS = findInvokers();

        private static List<ConvertInvoker> findInvokers() {
            List<ConvertInvoker> invokers = new ArrayList<>();
            MethodHandles.Lookup lookup = MethodHandles.publicLookup();
            for (Method method : BaseComputerHelper.class.getMethods()) {
                if (!CONVERT.equals(method.getName()) || method.getParameterCount() != 1 || Modifier.isStatic(method.getModifiers())) {
                    continue;
                }
                try {
                    invokers.add(new ConvertInvoker(method.getParameterTypes()[0], lookup.unreflect(method)));
                } catch (IllegalAccessException ex) {
                    throw new IllegalStateException("Unable to access BaseComputerHelper.convert", ex);
                }
            }
            return invokers;
        }

        private static Optional<ConvertInvoker> find(Class<?> valueType) {
            return CACHE.computeIfAbsent(valueType, type -> {
                ConvertInvoker best = null;
                int bestScore = Integer.MAX_VALUE;
                for (ConvertInvoker invoker : INVOKERS) {
                    int score = matchScore(type, invoker.parameterType());
                    if (score >= 0 && score < bestScore) {
                        best = invoker;
                        bestScore = score;
                    }
                }
                return Optional.ofNullable(best);
            });
        }

        private static int matchScore(Class<?> target, Class<?> parameter) {
            if (parameter == target) {
                return 0;
            }
            if (parameter.isPrimitive()) {
                if (target == box(parameter)) {
                    return 1;
                }
                if (target.isPrimitive()) {
                    return canWiden(target, parameter) ? 2 + wideningIndex(parameter) - wideningIndex(target) : -1;
                }
                Class<?> unboxed = unbox(target);
                if (unboxed != null && canWiden(unboxed, parameter)) {
                    return 3 + wideningIndex(parameter) - wideningIndex(unboxed);
                }
                return -1;
            }
            if (parameter.isAssignableFrom(target)) {
                int distance = inheritanceDistance(target, parameter);
                if (distance >= 0) {
                    return 10 + distance;
                }
            }
            return -1;
        }

        private static int inheritanceDistance(Class<?> from, Class<?> to) {
            if (from == to) {
                return 0;
            }
            Queue<Class<?>> queue = new ArrayDeque<>();
            Map<Class<?>, Integer> distances = new HashMap<>();
            queue.add(from);
            distances.put(from, 0);
            while (!queue.isEmpty()) {
                Class<?> current = queue.poll();
                int next = distances.get(current) + 1;
                Class<?> superClass = current.getSuperclass();
                if (superClass != null && !distances.containsKey(superClass)) {
                    if (superClass == to) {
                        return next;
                    }
                    distances.put(superClass, next);
                    queue.add(superClass);
                }
                for (Class<?> itf : current.getInterfaces()) {
                    if (!distances.containsKey(itf)) {
                        if (itf == to) {
                            return next;
                        }
                        distances.put(itf, next);
                        queue.add(itf);
                    }
                }
            }
            return -1;
        }

        private static boolean canWiden(Class<?> from, Class<?> to) {
            if (from == to) {
                return true;
            }
            if (from == byte.class) {
                return to == short.class || to == int.class || to == long.class || to == float.class || to == double.class;
            } else if (from == short.class) {
                return to == int.class || to == long.class || to == float.class || to == double.class;
            } else if (from == char.class) {
                return to == int.class || to == long.class || to == float.class || to == double.class;
            } else if (from == int.class) {
                return to == long.class || to == float.class || to == double.class;
            } else if (from == long.class) {
                return to == float.class || to == double.class;
            } else if (from == float.class) {
                return to == double.class;
            }
            return false;
        }

        private static int wideningIndex(Class<?> type) {
            if (type == byte.class) {
                return 0;
            } else if (type == short.class) {
                return 1;
            } else if (type == char.class) {
                return 2;
            } else if (type == int.class) {
                return 3;
            } else if (type == long.class) {
                return 4;
            } else if (type == float.class) {
                return 5;
            } else if (type == double.class) {
                return 6;
            }
            return -1;
        }

        private static Class<?> box(Class<?> primitive) {
            if (primitive == boolean.class) {
                return Boolean.class;
            } else if (primitive == byte.class) {
                return Byte.class;
            } else if (primitive == short.class) {
                return Short.class;
            } else if (primitive == char.class) {
                return Character.class;
            } else if (primitive == int.class) {
                return Integer.class;
            } else if (primitive == long.class) {
                return Long.class;
            } else if (primitive == float.class) {
                return Float.class;
            } else if (primitive == double.class) {
                return Double.class;
            }
            return Void.class;
        }

        @Nullable
        private static Class<?> unbox(Class<?> boxed) {
            if (boxed == Boolean.class) {
                return boolean.class;
            } else if (boxed == Byte.class) {
                return byte.class;
            } else if (boxed == Short.class) {
                return short.class;
            } else if (boxed == Character.class) {
                return char.class;
            } else if (boxed == Integer.class) {
                return int.class;
            } else if (boxed == Long.class) {
                return long.class;
            } else if (boxed == Float.class) {
                return float.class;
            } else if (boxed == Double.class) {
                return double.class;
            }
            return null;
        }
    }
}
