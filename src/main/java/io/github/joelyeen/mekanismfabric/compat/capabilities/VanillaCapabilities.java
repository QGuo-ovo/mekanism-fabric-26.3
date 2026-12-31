package io.github.joelyeen.mekanismfabric.compat.capabilities;

import io.github.joelyeen.mekanismfabric.compat.fluids.FluidType;
import io.github.joelyeen.mekanismfabric.compat.transfer.ResourceHandler;
import io.github.joelyeen.mekanismfabric.compat.transfer.TransferPreconditions;
import io.github.joelyeen.mekanismfabric.compat.transfer.fluid.FluidResource;
import io.github.joelyeen.mekanismfabric.compat.transfer.item.ContainerResourceHandler;
import io.github.joelyeen.mekanismfabric.compat.transfer.item.ItemResource;
import io.github.joelyeen.mekanismfabric.compat.transfer.transaction.TransactionContext;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.SlottedStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleSlotStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainerHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Fallback providers for vanilla blocks/entities and native Fabric storage bridges. Item handlers delegate first to
 * Fabric's {@link ItemStorage#SIDED} (which includes Fabric's vanilla container adapters and third-party providers) and
 * fall back to a {@link ContainerResourceHandler}; fluid handlers delegate to {@link FluidStorage#SIDED}.
 */
final class VanillaCapabilities {

    private VanillaCapabilities() {
    }

    @SuppressWarnings("unchecked")
    static <T, C> T queryEntity(Entity entity, EntityCapability<T, C> capability, C context) {
        if (capability == (EntityCapability<?, ?>) Capabilities.Item.ENTITY && entity instanceof Player player) {
            return (T) io.github.joelyeen.mekanismfabric.compat.transfer.access.PlayerInventoryWrapper.of(player).getAllSlots();
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    static <T, C> T queryItem(ItemStack stack, ItemCapability<T, C> capability, C context) {
        if (!(context instanceof io.github.joelyeen.mekanismfabric.compat.transfer.access.ItemAccess itemAccess)) {
            return null;
        }
        if (capability == (ItemCapability<?, ?>) Capabilities.Fluid.ITEM) {
            Storage<FluidVariant> fluids = FluidStorage.ITEM.find(stack, new ItemAccessContainerContext(itemAccess));
            if (fluids != null) {
                FabricFluidStorageAdapter adapter = new FabricFluidStorageAdapter(fluids);
                return adapter.size() > 0 ? (T) adapter : null;
            }
            return null;
        }
        if (capability == (ItemCapability<?, ?>) Capabilities.Item.ITEM) {
            Storage<ItemVariant> items = ItemStorage.ITEM.find(stack, new ItemAccessContainerContext(itemAccess));
            if (items != null) {
                FabricItemStorageAdapter adapter = new FabricItemStorageAdapter(items);
                return adapter.size() > 0 ? (T) adapter : null;
            }
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    static <T, C> T queryBlock(Level level, BlockCapability<T, C> capability, BlockPos pos, BlockState state, BlockEntity blockEntity, C context) {
        Direction side = context instanceof Direction direction ? direction : null;
        if (capability == (BlockCapability<?, ?>) Capabilities.Item.BLOCK) {
            Storage<ItemVariant> fabricStorage = ItemStorage.SIDED.find(level, pos, state, blockEntity, side);
            if (fabricStorage != null) {
                FabricItemStorageAdapter adapter = new FabricItemStorageAdapter(fabricStorage);
                if (adapter.size() > 0) {
                    return (T) adapter;
                }
            }
            Container container = vanillaContainer(level, pos, state, blockEntity);
            if (container != null && container.getContainerSize() > 0) {
                return (T) new ContainerResourceHandler(container, side);
            }
            return null;
        }
        if (capability == (BlockCapability<?, ?>) Capabilities.Fluid.BLOCK) {
            Storage<FluidVariant> fabricFluids = FluidStorage.SIDED.find(level, pos, state, blockEntity, side);
            if (fabricFluids != null) {
                FabricFluidStorageAdapter adapter = new FabricFluidStorageAdapter(fabricFluids);
                if (adapter.size() > 0) {
                    return (T) adapter;
                }
            }
        }
        return null;
    }

    private static @Nullable Container vanillaContainer(Level level, BlockPos pos, BlockState state, BlockEntity blockEntity) {
        Container container = null;
        if (state.getBlock() instanceof ChestBlock chest) {
            container = ChestBlock.getContainer(chest, state, level, pos, true);
        } else if (state.getBlock() instanceof WorldlyContainerHolder holder) {
            container = holder.getContainer(state, level, pos);
        }
        if (container == null && blockEntity instanceof Container containerBe) {
            container = containerBe;
        }
        return container;
    }

    private static net.fabricmc.fabric.api.transfer.v1.transaction.Transaction openFabricSimulation() {
        net.fabricmc.fabric.api.transfer.v1.transaction.Transaction current = net.fabricmc.fabric.api.transfer.v1.transaction.Transaction.getCurrentUnsafe() instanceof net.fabricmc.fabric.api.transfer.v1.transaction.Transaction t
              ? t : null;
        return current != null
              ? net.fabricmc.fabric.api.transfer.v1.transaction.Transaction.openNested(current)
              : net.fabricmc.fabric.api.transfer.v1.transaction.Transaction.openOuter();
    }

    private static net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext fabricTx(TransactionContext transaction) {
        return io.github.joelyeen.mekanismfabric.compat.transfer.transaction.Transaction.toFabric(transaction);
    }

    private static long toMillibuckets(long droplets) {
        if (droplets <= 0) {
            return 0;
        }
        return droplets / (FluidConstants.BUCKET / FluidType.BUCKET_VOLUME);
    }

    private static long toDroplets(long millibuckets) {
        return millibuckets * (FluidConstants.BUCKET / FluidType.BUCKET_VOLUME);
    }

    /** Adapts a Fabric item {@link Storage} to Mekanism's indexed {@link ResourceHandler} API. */
    private static final class FabricItemStorageAdapter implements ResourceHandler<ItemResource> {

        private final Storage<ItemVariant> storage;
        private final List<SingleSlotStorage<ItemVariant>> slots;
        private final List<StorageView<ItemVariant>> views;

        @SuppressWarnings("unchecked")
        FabricItemStorageAdapter(Storage<ItemVariant> storage) {
            this.storage = storage;
            if (storage instanceof SlottedStorage<?> slotted) {
                SlottedStorage<ItemVariant> typed = (SlottedStorage<ItemVariant>) slotted;
                this.slots = new ArrayList<>(typed.getSlotCount());
                for (int i = 0; i < typed.getSlotCount(); i++) {
                    this.slots.add(typed.getSlot(i));
                }
                this.views = null;
            } else {
                this.slots = null;
                this.views = new ArrayList<>();
                for (StorageView<ItemVariant> view : storage) {
                    this.views.add(view);
                }
            }
        }

        private StorageView<ItemVariant> view(int index) {
            return slots != null ? slots.get(index) : views.get(index);
        }

        @Override
        public int size() {
            return slots != null ? slots.size() : views.size();
        }

        @Override
        public ItemResource getResource(int index) {
            ItemVariant variant = view(index).getResource();
            return variant.isBlank() ? ItemResource.EMPTY : ItemResource.of(variant.typeHolder(), variant.getComponentsPatch());
        }

        @Override
        public long getAmountAsLong(int index) {
            return view(index).getAmount();
        }

        @Override
        public long getCapacityAsLong(int index, ItemResource resource) {
            long capacity = view(index).getCapacity();
            if (!resource.isEmpty()) {
                capacity = Math.min(capacity, resource.getMaxStackSize());
            }
            return Math.max(0, capacity);
        }

        @Override
        public boolean isValid(int index, ItemResource resource) {
            if (resource.isEmpty()) {
                return true;
            }
            try (net.fabricmc.fabric.api.transfer.v1.transaction.Transaction tx = openFabricSimulation()) {
                long inserted = target(index).insert(variantOf(resource), 1, tx);
                return inserted > 0;
            }
        }

        private Storage<ItemVariant> target(int index) {
            return slots != null ? slots.get(index) : storage;
        }

        private static ItemVariant variantOf(ItemResource resource) {
            return ItemVariant.of(resource.getItem(), resource.getComponentsPatch());
        }

        @Override
        public int insert(int index, ItemResource resource, int amount, TransactionContext transaction) {
            TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
            if (amount == 0) {
                return 0;
            }
            if (transaction == null) {
                try (net.fabricmc.fabric.api.transfer.v1.transaction.Transaction tx = openFabricSimulation()) {
                    int inserted = insertInto(target(index), resource, amount, tx);
                    if (inserted > 0) {
                        tx.commit();
                    }
                    return inserted;
                }
            }
            return insertInto(target(index), resource, amount, fabricTx(transaction));
        }

        private static int insertInto(Storage<ItemVariant> target, ItemResource resource, int amount,
              net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext tx) {
            return (int) Math.min(Integer.MAX_VALUE, target.insert(variantOf(resource), amount, tx));
        }

        @Override
        public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
            TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
            if (amount == 0 || resource.isEmpty() || !resource.equals(getResource(index))) {
                return 0;
            }
            if (transaction == null) {
                try (net.fabricmc.fabric.api.transfer.v1.transaction.Transaction tx = openFabricSimulation()) {
                    int extracted = extractFrom(view(index), resource, amount, tx);
                    if (extracted > 0) {
                        tx.commit();
                    }
                    return extracted;
                }
            }
            return extractFrom(view(index), resource, amount, fabricTx(transaction));
        }

        private static int extractFrom(StorageView<ItemVariant> view, ItemResource resource, int amount,
              net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext tx) {
            return (int) Math.min(Integer.MAX_VALUE, view.extract(variantOf(resource), amount, tx));
        }
    }

    /** Adapts a Fabric fluid {@link Storage} (droplets) to Mekanism's mB {@link ResourceHandler} API. */
    private static final class FabricFluidStorageAdapter implements ResourceHandler<FluidResource> {

        private final Storage<FluidVariant> storage;
        private final List<SingleSlotStorage<FluidVariant>> slots;
        private final List<StorageView<FluidVariant>> views;

        @SuppressWarnings("unchecked")
        FabricFluidStorageAdapter(Storage<FluidVariant> storage) {
            this.storage = storage;
            if (storage instanceof SlottedStorage<?> slotted) {
                SlottedStorage<FluidVariant> typed = (SlottedStorage<FluidVariant>) slotted;
                this.slots = new ArrayList<>(typed.getSlotCount());
                for (int i = 0; i < typed.getSlotCount(); i++) {
                    this.slots.add(typed.getSlot(i));
                }
                this.views = null;
            } else {
                this.slots = null;
                this.views = new ArrayList<>();
                for (StorageView<FluidVariant> view : storage) {
                    this.views.add(view);
                }
            }
        }

        private StorageView<FluidVariant> view(int index) {
            return slots != null ? slots.get(index) : views.get(index);
        }

        private Storage<FluidVariant> target(int index) {
            return slots != null ? slots.get(index) : storage;
        }

        @Override
        public int size() {
            return slots != null ? slots.size() : views.size();
        }

        @Override
        public FluidResource getResource(int index) {
            FluidVariant variant = view(index).getResource();
            return variant.isBlank() ? FluidResource.EMPTY : FluidResource.of(variant.typeHolder(), variant.getComponentsPatch());
        }

        @Override
        public long getAmountAsLong(int index) {
            return toMillibuckets(view(index).getAmount());
        }

        @Override
        public long getCapacityAsLong(int index, FluidResource resource) {
            return toMillibuckets(view(index).getCapacity());
        }

        @Override
        public boolean isValid(int index, FluidResource resource) {
            if (resource.isEmpty()) {
                return true;
            }
            try (net.fabricmc.fabric.api.transfer.v1.transaction.Transaction tx = openFabricSimulation()) {
                long inserted = target(index).insert(variantOf(resource), toDroplets(FluidType.BUCKET_VOLUME), tx);
                return inserted >= toDroplets(FluidType.BUCKET_VOLUME);
            }
        }

        private static FluidVariant variantOf(FluidResource resource) {
            return FluidVariant.of(resource.getFluid(), resource.getComponentsPatch());
        }

        @Override
        public int insert(int index, FluidResource resource, int amount, TransactionContext transaction) {
            TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
            if (amount == 0) {
                return 0;
            }
            if (transaction == null) {
                try (net.fabricmc.fabric.api.transfer.v1.transaction.Transaction tx = openFabricSimulation()) {
                    long inserted = target(index).insert(variantOf(resource), toDroplets(amount), tx);
                    long mb = toMillibuckets(inserted);
                    if (mb > 0) {
                        tx.commit();
                    }
                    return (int) Math.min(Integer.MAX_VALUE, mb);
                }
            }
            long inserted = target(index).insert(variantOf(resource), toDroplets(amount), fabricTx(transaction));
            return (int) Math.min(Integer.MAX_VALUE, toMillibuckets(inserted));
        }

        @Override
        public int extract(int index, FluidResource resource, int amount, TransactionContext transaction) {
            TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
            if (amount == 0 || resource.isEmpty() || !resource.equals(getResource(index))) {
                return 0;
            }
            if (transaction == null) {
                try (net.fabricmc.fabric.api.transfer.v1.transaction.Transaction tx = openFabricSimulation()) {
                    long extracted = view(index).extract(variantOf(resource), toDroplets(amount), tx);
                    long mb = toMillibuckets(extracted);
                    if (mb > 0) {
                        tx.commit();
                    }
                    return (int) Math.min(Integer.MAX_VALUE, mb);
                }
            }
            long extracted = view(index).extract(variantOf(resource), toDroplets(amount), fabricTx(transaction));
            return (int) Math.min(Integer.MAX_VALUE, toMillibuckets(extracted));
        }
    }

    /** Minimal {@link ContainerItemContext} backed by a Mekanism {@link io.github.joelyeen.mekanismfabric.compat.transfer.access.ItemAccess}. */
    private static final class ItemAccessContainerContext implements ContainerItemContext {

        private final ItemAccessSlot main;

        ItemAccessContainerContext(io.github.joelyeen.mekanismfabric.compat.transfer.access.ItemAccess access) {
            this.main = new ItemAccessSlot(access);
        }

        @Override
        public SingleSlotStorage<ItemVariant> getMainSlot() {
            return main;
        }

        @Override
        public long insertOverflow(ItemVariant variant, long maxAmount, net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext transactionContext) {
            return 0;
        }

        @Override
        public List<SingleSlotStorage<ItemVariant>> getAdditionalSlots() {
            return List.of();
        }
    }

    /** Single-slot Fabric item storage view delegating to a Mekanism item access. */
    private static final class ItemAccessSlot implements SingleSlotStorage<ItemVariant> {

        private final io.github.joelyeen.mekanismfabric.compat.transfer.access.ItemAccess access;

        ItemAccessSlot(io.github.joelyeen.mekanismfabric.compat.transfer.access.ItemAccess access) {
            this.access = access;
        }

        @Override
        public long insert(ItemVariant resource, long maxAmount, net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext transactionContext) {
            if (resource.isBlank() || maxAmount <= 0) {
                return 0;
            }
            ItemResource resourceAdapter = ItemResource.of(resource.typeHolder(), resource.getComponentsPatch());
            return access.insert(resourceAdapter, (int) Math.min(Integer.MAX_VALUE, maxAmount),
                  io.github.joelyeen.mekanismfabric.compat.transfer.transaction.Transaction.fromFabric(transactionContext));
        }

        @Override
        public long extract(ItemVariant resource, long maxAmount, net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext transactionContext) {
            if (resource.isBlank() || maxAmount <= 0) {
                return 0;
            }
            ItemResource resourceAdapter = ItemResource.of(resource.typeHolder(), resource.getComponentsPatch());
            return access.extract(resourceAdapter, (int) Math.min(Integer.MAX_VALUE, maxAmount),
                  io.github.joelyeen.mekanismfabric.compat.transfer.transaction.Transaction.fromFabric(transactionContext));
        }

        @Override
        public boolean isResourceBlank() {
            return access.getResource().isEmpty();
        }

        @Override
        public ItemVariant getResource() {
            ItemResource current = access.getResource();
            return current.isEmpty() ? ItemVariant.blank() : ItemVariant.of(current.getItem(), current.getComponentsPatch());
        }

        @Override
        public long getAmount() {
            return access.getAmount();
        }

        @Override
        public long getCapacity() {
            ItemResource current = access.getResource();
            return current.isEmpty() ? 99 : current.getMaxStackSize();
        }
    }
}

