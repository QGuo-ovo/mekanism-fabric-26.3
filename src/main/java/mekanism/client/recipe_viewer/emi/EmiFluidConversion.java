package mekanism.client.recipe_viewer.emi;

import com.google.common.primitives.Ints;
import dev.emi.emi.config.FluidUnit;
import io.github.joelyeen.mekanismfabric.compat.fluids.FluidType;

/**
 * Converts between Mekanism's compat FluidStack amounts (mB, 1000 per bucket) and pf-emi's fluid amounts
 * (droplets, FluidUnit.BUCKET per bucket).
 */
public final class EmiFluidConversion {

    /** 81 on pf-emi Fabric (81000 droplets / 1000 mB), 1 on Forge-style EMI. */
    public static final long MB_TO_DROPLETS = FluidUnit.BUCKET / FluidType.BUCKET_VOLUME;

    private EmiFluidConversion() {
    }

    /** Converts a compat FluidStack amount in mB to EMI droplets. */
    public static long toEmiAmount(long millibuckets) {
        return Math.multiplyExact(millibuckets, MB_TO_DROPLETS);
    }

    /** Converts EMI droplets to a compat FluidStack amount in mB, clamped to int range. */
    public static int toMillibuckets(long droplets) {
        return Ints.saturatedCast(droplets / MB_TO_DROPLETS);
    }
}
