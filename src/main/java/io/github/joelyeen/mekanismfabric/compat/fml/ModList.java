package io.github.joelyeen.mekanismfabric.compat.fml;

import io.github.joelyeen.mekanismfabric.compat.config.ModContainer;
import io.github.joelyeen.mekanismfabric.compat.fml.scan.ModFileScanData;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.loader.api.FabricLoader;

/** View over FabricLoader's loaded mods exposing compat {@link ModContainer}s and annotation scan data. */
public final class ModList {

    private static final ModList INSTANCE = new ModList();

    private final Map<String, ModContainer> containers = new ConcurrentHashMap<>();
    private volatile List<ModFileScanData> scanData;

    private ModList() {
    }

    public static ModList get() {
        return INSTANCE;
    }

    public boolean isLoaded(String modId) {
        return FabricLoader.getInstance().isModLoaded(modId);
    }

    public Optional<ModContainer> getModContainerById(String modId) {
        if (!FabricLoader.getInstance().isModLoaded(modId)) {
            return Optional.empty();
        }
        return Optional.of(containers.computeIfAbsent(modId, ModContainer::new));
    }

    /** @return compat containers for all loaded Fabric mods. */
    public List<ModContainer> getMods() {
        List<ModContainer> result = new ArrayList<>();
        for (net.fabricmc.loader.api.ModContainer container : FabricLoader.getInstance().getAllMods()) {
            result.add(containers.computeIfAbsent(container.getMetadata().getId(), ModContainer::new));
        }
        return List.copyOf(result);
    }

    public synchronized List<ModFileScanData> getAllScanData() {
        if (scanData == null) {
            List<ModFileScanData> found = new ArrayList<>();
            for (net.fabricmc.loader.api.ModContainer container : FabricLoader.getInstance().getAllMods()) {
                var metadata = container.getMetadata();
                String id = metadata.getId();
                if (id.equals("mekanism") || id.startsWith("mekanism") || metadata.containsCustomValue("mekanism:scan")) {
                    try {
                        found.add(ModFileScanData.scan(container));
                    } catch (RuntimeException e) {
                        org.slf4j.LoggerFactory.getLogger("Mekanism/ModList").warn("Failed to scan annotations of mod {}", id, e);
                    }
                }
            }
            scanData = List.copyOf(found);
        }
        return scanData;
    }
}
