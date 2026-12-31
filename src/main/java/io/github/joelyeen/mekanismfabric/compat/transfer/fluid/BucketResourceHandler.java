package io.github.joelyeen.mekanismfabric.compat.transfer.fluid;

import io.github.joelyeen.mekanismfabric.compat.fluids.FluidType;
import io.github.joelyeen.mekanismfabric.compat.transfer.ResourceHandler;
import io.github.joelyeen.mekanismfabric.compat.transfer.access.ItemAccess;
import io.github.joelyeen.mekanismfabric.compat.transfer.item.ItemResource;
import io.github.joelyeen.mekanismfabric.compat.transfer.transaction.Transaction;
import io.github.joelyeen.mekanismfabric.compat.transfer.transaction.TransactionContext;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStackTemplate;

/** Single-slot fluid handler exposing a filled vanilla bucket's contents; draining swaps to its crafting remainder. */
public class BucketResourceHandler implements ResourceHandler<FluidResource> {

    private final ItemAccess access;

    public BucketResourceHandler(ItemAccess access) {
        this.access = access;
    }

    private FluidResource content() {
        if (access.getAmount() < 1) {
            return FluidResource.EMPTY;
        }
        ItemResource item = access.getResource();
        if (!item.isEmpty() && item.getItem() instanceof BucketItem bucket) {
            FluidResource resource = FluidResource.of(bucket.getContent());
            return resource.isEmpty() ? FluidResource.EMPTY : resource;
        }
        return FluidResource.EMPTY;
    }

    @Override
    public int size() {
        return 1;
    }

    @Override
    public FluidResource getResource(int index) {
        checkIndex(index);
        return content();
    }

    @Override
    public long getAmountAsLong(int index) {
        checkIndex(index);
        return content().isEmpty() ? 0 : FluidType.BUCKET_VOLUME;
    }

    @Override
    public long getCapacityAsLong(int index, FluidResource resource) {
        checkIndex(index);
        return FluidType.BUCKET_VOLUME;
    }

    @Override
    public boolean isValid(int index, FluidResource resource) {
        checkIndex(index);
        return !resource.isEmpty() && resource.equals(content());
    }

    @Override
    public int insert(int index, FluidResource resource, int amount, TransactionContext transaction) {
        //A filled bucket is a single-use container of its fluid; refilling the same item in place is not supported
        checkIndex(index);
        return 0;
    }

    @Override
    public int extract(int index, FluidResource resource, int amount, TransactionContext transaction) {
        checkIndex(index);
        FluidResource current = content();
        if (amount < FluidType.BUCKET_VOLUME || current.isEmpty() || !resource.equals(current) || access.getAmount() != 1) {
            return 0;
        }
        ItemResource bucketItem = access.getResource();
        ItemStackTemplate remainder = bucketItem.toStack(1).getCraftingRemainder();
        ItemResource remainderResource = remainder == null ? ItemResource.EMPTY : ItemResource.of(remainder);
        try (Transaction nested = Transaction.open(transaction)) {
            if (access.extract(bucketItem, 1, nested) != 1) {
                return 0;
            }
            if (!remainderResource.isEmpty() && access.insert(remainderResource, 1, nested) != 1) {
                //Try full exchange as a fallback for accesses that replace the item in one step
                if (access.exchange(remainderResource, 1, nested) != 1) {
                    return 0;
                }
            }
            nested.commit();
            return FluidType.BUCKET_VOLUME;
        }
    }

    private static void checkIndex(int index) {
        if (index != 0) {
            throw new IndexOutOfBoundsException("BucketResourceHandler has one slot (0), got " + index);
        }
    }
}
