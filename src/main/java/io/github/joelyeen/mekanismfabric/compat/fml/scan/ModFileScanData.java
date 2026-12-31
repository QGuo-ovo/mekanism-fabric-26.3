package io.github.joelyeen.mekanismfabric.compat.fml.scan;

import java.io.IOException;
import java.io.InputStream;
import java.lang.annotation.ElementType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import net.fabricmc.loader.api.ModContainer;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Annotation scan data of a mod's class files, read with ASM without loading the classes.
 * Individual unreadable class files are skipped (logged at debug) so one bad entry never aborts scanning
 * the remaining classes of the mod.
 */
public final class ModFileScanData {

    private static final Logger LOGGER = LoggerFactory.getLogger("Mekanism/ModFileScanData");

    /** Only annotations whose descriptor starts with this are kept, to keep scanning cheap. */
    private static final String ANNOTATION_PREFIX = "Lmekanism/";

    public record AnnotationData(Type annotationType, ElementType targetType, Type clazz, String memberName, Map<String, Object> annotationData) {
    }

    private final List<AnnotationData> annotations = new ArrayList<>();
    private final Set<String> seenKeys = new HashSet<>();
    private final Set<String> scannedClasses = new HashSet<>();
    private final IModFileInfo info;

    private ModFileScanData(IModFileInfo info) {
        this.info = info;
    }

    public List<AnnotationData> getAnnotations() {
        return List.copyOf(annotations);
    }

    public List<IModFileInfo> getIModInfoData() {
        return List.of(info);
    }

    public static ModFileScanData scan(ModContainer container) {
        ModFileScanData data = new ModFileScanData(new IModFileInfo(container.getMetadata().getId()));
        for (Path root : container.getRootPaths()) {
            data.scanRoot(root);
        }
        return data;
    }

    private void scanRoot(Path root) {
        try {
            if (Files.isDirectory(root)) {
                try (Stream<Path> files = Files.walk(root)) {
                    for (Path path : files.filter(p -> Files.isRegularFile(p) && p.toString().endsWith(".class")).toList()) {
                        scanFile(path);
                    }
                }
            } else if (Files.isRegularFile(root) && root.toString().endsWith(".jar")) {
                try (ZipFile zip = new ZipFile(root.toFile())) {
                    var entries = zip.entries();
                    while (entries.hasMoreElements()) {
                        ZipEntry entry = entries.nextElement();
                        if (!entry.isDirectory() && entry.getName().endsWith(".class")) {
                            try (InputStream in = zip.getInputStream(entry)) {
                                scanStream(in, entry.getName());
                            } catch (IOException | RuntimeException e) {
                                LOGGER.debug("Skipping unreadable entry {} in {}: {}", entry.getName(), root, e.toString());
                            }
                        }
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Could not walk scan root {} of {}: {}", root, info.modId(), e.toString());
        }
    }

    private void scanFile(Path path) {
        try (InputStream stream = Files.newInputStream(path)) {
            scanStream(stream, path.toString());
        } catch (IOException | RuntimeException e) {
            LOGGER.debug("Skipping unreadable class {}: {}", path, e.toString());
        }
    }

    private void scanStream(InputStream stream, String label) throws IOException {
        try {
            new ClassReader(stream).accept(new ClassVisitor(Opcodes.ASM9) {
                private Type clazz;

                @Override
                public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
                    clazz = Type.getObjectType(name);
                    scannedClasses.add(name);
                }

                @Override
                public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
                    return annotation(descriptor, ElementType.TYPE, clazz, clazz.getClassName());
                }

                @Override
                public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
                    return new FieldVisitor(Opcodes.ASM9) {
                        @Override
                        public AnnotationVisitor visitAnnotation(String annotationDescriptor, boolean visible) {
                            return annotation(annotationDescriptor, ElementType.FIELD, clazz, name);
                        }
                    };
                }

                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public AnnotationVisitor visitAnnotation(String annotationDescriptor, boolean visible) {
                            return annotation(annotationDescriptor, ElementType.METHOD, clazz, name + descriptor);
                        }
                    };
                }
            }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        } catch (RuntimeException e) {
            LOGGER.debug("Failed to parse class file {}: {}", label, e.toString());
        }
    }

    private AnnotationVisitor annotation(String descriptor, ElementType target, Type clazz, String member) {
        if (!descriptor.startsWith(ANNOTATION_PREFIX) || clazz == null) {
            return null;
        }
        Map<String, Object> values = new LinkedHashMap<>();
        return new AnnotationVisitor(Opcodes.ASM9) {
            @Override
            public void visit(String name, Object value) {
                values.put(name, value);
            }

            @Override
            public void visitEnum(String name, String enumDescriptor, String value) {
                values.put(name, new ModAnnotation.EnumHolder(enumDescriptor, value));
            }

            @Override
            public AnnotationVisitor visitArray(String name) {
                List<Object> list = new ArrayList<>();
                values.put(name, list);
                return new AnnotationVisitor(Opcodes.ASM9) {
                    @Override
                    public void visit(String ignored, Object value) {
                        list.add(value);
                    }

                    @Override
                    public void visitEnum(String ignored, String enumDescriptor, String value) {
                        list.add(new ModAnnotation.EnumHolder(enumDescriptor, value));
                    }
                };
            }

            @Override
            public void visitEnd() {
                String key = descriptor + "|" + target + "|" + clazz.getInternalName() + "|" + member;
                if (seenKeys.add(key)) {
                    annotations.add(new AnnotationData(Type.getType(descriptor), target, clazz, member, values));
                }
            }
        };
    }
}
