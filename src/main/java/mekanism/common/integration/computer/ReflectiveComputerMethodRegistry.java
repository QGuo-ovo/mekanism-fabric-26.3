package mekanism.common.integration.computer;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.CodeSource;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import mekanism.common.Mekanism;
import mekanism.common.integration.computer.annotation.ComputerMethod;
import mekanism.common.integration.computer.annotation.SyntheticComputerMethod;
import mekanism.common.integration.computer.annotation.WrappingComputerMethod;

/// Replacement for the upstream compile time `annotation-processor` module. It scans the class files of the mod for
/// `@ComputerMethod`, `@SyntheticComputerMethod` and `@WrappingComputerMethod` and registers a [ReflectiveComputerMethodFactory] for every annotated class.
///
/// This produces the same [MethodData] tables as the generated `ComputerMethodFactory` subclasses, but resolves the members reflectively at factory construction time.
/// The annotations therefore have to be retained at runtime (`RetentionPolicy.RUNTIME`).
public final class ReflectiveComputerMethodRegistry implements IComputerMethodRegistry {

    private static final byte[][] ANNOTATION_DESCRIPTORS = {
          descriptor("ComputerMethod"),
          descriptor("SyntheticComputerMethod"),
          descriptor("WrappingComputerMethod")
    };

    private static byte[] descriptor(String simpleName) {
        return ("Lmekanism/common/integration/computer/annotation/" + simpleName + ";").getBytes(StandardCharsets.US_ASCII);
    }

    @Override
    public void register() {
        ClassLoader loader = ReflectiveComputerMethodRegistry.class.getClassLoader();
        List<String> classNames = discoverClassNames();
        classNames.sort(String::compareTo);
        int registered = 0;
        for (String className : classNames) {
            Class<?> clazz;
            try {
                clazz = Class.forName(className, false, loader);
            } catch (Throwable t) {
                Mekanism.logger.error("Failed to load class '{}' while looking for computer methods", className, t);
                continue;
            }
            if (!hasComputerAnnotations(clazz)) {
                continue;
            }
            registerClass(clazz);
            registered++;
        }
        if (registered == 0) {
            Mekanism.logger.error("Found no classes annotated with @ComputerMethod/@SyntheticComputerMethod/@WrappingComputerMethod; computer integration will be unavailable");
        }
    }

    private static void registerClass(Class<?> clazz) {
        registerFactory(clazz, clazz.isInterface() ? new Class<?>[0] : superClasses(clazz));
    }

    private static <T> void registerFactory(Class<T> clazz, Class<?>[] parents) {
        Supplier<ComputerMethodFactory<T>> supplier = () -> {
            try {
                return new ReflectiveComputerMethodFactory<>(clazz);
            } catch (RuntimeException | LinkageError ex) {
                Mekanism.logger.error("Failed to build computer method factory for {}", clazz.getName(), ex);
                throw ex;
            }
        };
        if (clazz.isInterface()) {
            FactoryRegistry.registerInterface(clazz, supplier);
        } else {
            FactoryRegistry.register(clazz, supplier, parents);
        }
    }

    /// All Mekanism superclasses of the given class, ordered from the topmost superclass down to the direct superclass.
    private static Class<?>[] superClasses(Class<?> clazz) {
        List<Class<?>> parents = new ArrayList<>();
        for (Class<?> parent = clazz.getSuperclass(); parent != null && parent != Object.class; parent = parent.getSuperclass()) {
            if (parent.getName().startsWith("mekanism.")) {
                parents.add(0, parent);
            }
        }
        return parents.toArray(new Class<?>[0]);
    }

    private static boolean hasComputerAnnotations(Class<?> clazz) {
        try {
            for (Method method : clazz.getDeclaredMethods()) {
                if (method.isSynthetic() || method.isBridge()) {
                    continue;
                }
                if (method.isAnnotationPresent(ComputerMethod.class) || method.isAnnotationPresent(WrappingComputerMethod.class)) {
                    return true;
                }
            }
            for (Field field : clazz.getDeclaredFields()) {
                if (field.isSynthetic()) {
                    continue;
                }
                if (field.isAnnotationPresent(SyntheticComputerMethod.class) || field.isAnnotationPresent(WrappingComputerMethod.class)) {
                    return true;
                }
            }
        } catch (Throwable t) {
            Mekanism.logger.error("Failed to inspect class '{}' for computer methods", clazz.getName(), t);
        }
        return false;
    }

    private static List<String> discoverClassNames() {
        Set<String> names = new LinkedHashSet<>();
        Set<Path> scannedRoots = new LinkedHashSet<>();
        try {
            CodeSource source = ReflectiveComputerMethodRegistry.class.getProtectionDomain().getCodeSource();
            URL location = source == null ? null : source.getLocation();
            if (location != null && "file".equals(location.getProtocol())) {
                URI uri = location.toURI();
                scanRoot(Paths.get(uri), names, scannedRoots);
            }
        } catch (Exception ex) {
            Mekanism.logger.error("Failed to scan class files for computer method annotations", ex);
        }
        //Addon modules of this mod (mekanismgenerators, mekanismtools, ...) ship their own annotated classes, so scan their roots as well
        try {
            for (ModContainer container : FabricLoader.getInstance().getAllMods()) {
                String modId = container.getMetadata().getId();
                if (modId.equals("mekanism") || modId.startsWith("mekanism")) {
                    for (Path root : container.getRootPaths()) {
                        try {
                            scanRoot(root, names, scannedRoots);
                        } catch (Exception ex) {
                            Mekanism.logger.error("Failed to scan root {} of mod {} for computer method annotations", root, modId, ex);
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
            //Not running under the Fabric loader (for example a plain unit test); the own code source scan above already ran
        }
        return new ArrayList<>(names);
    }

    /// Scans a single class path root (a directory or a jar file) for class files that mention one of the computer method annotations.
    static void scanRoot(Path root, Set<String> names, Set<Path> scannedRoots) throws IOException {
        if (root == null) {
            return;
        }
        Path normalized = root.toAbsolutePath().normalize();
        if (!scannedRoots.add(normalized)) {
            return;
        }
        if (Files.isDirectory(normalized)) {
            Path base = normalized.resolve("mekanism");
            if (Files.isDirectory(base)) {
                try (Stream<Path> stream = Files.walk(base)) {
                    for (Path file : (Iterable<Path>) stream.filter(p -> p.toString().endsWith(".class"))::iterator) {
                        String relative = normalized.relativize(file).toString().replace('\\', '/');
                        if (containsAnnotationDescriptor(Files.readAllBytes(file))) {
                            addClassName(relative, names);
                        }
                    }
                }
            }
        } else if (Files.isRegularFile(normalized)) {
            try (ZipFile zip = new ZipFile(normalized.toFile())) {
                Enumeration<? extends ZipEntry> entries = zip.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry entry = entries.nextElement();
                    String entryName = entry.getName();
                    if (!entry.isDirectory() && entryName.startsWith("mekanism/") && entryName.endsWith(".class")) {
                        byte[] bytes;
                        try (InputStream in = zip.getInputStream(entry)) {
                            bytes = in.readAllBytes();
                        }
                        if (containsAnnotationDescriptor(bytes)) {
                            addClassName(entryName, names);
                        }
                    }
                }
            }
        }
    }

    private static void addClassName(String resourcePath, Set<String> names) {
        String withoutSuffix = resourcePath.substring(0, resourcePath.length() - ".class".length());
        if (withoutSuffix.endsWith("package-info") || withoutSuffix.endsWith("module-info")) {
            return;
        }
        names.add(withoutSuffix.replace('/', '.'));
    }

    private static boolean containsAnnotationDescriptor(byte[] classBytes) {
        for (byte[] descriptor : ANNOTATION_DESCRIPTORS) {
            if (indexOf(classBytes, descriptor) >= 0) {
                return true;
            }
        }
        return false;
    }

    private static int indexOf(byte[] data, byte[] pattern) {
        outer:
        for (int i = 0; i <= data.length - pattern.length; i++) {
            for (int j = 0; j < pattern.length; j++) {
                if (data[i + j] != pattern[j]) {
                    continue outer;
                }
            }
            return i;
        }
        return -1;
    }
}
