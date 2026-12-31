package mekanism.client.recipe_viewer.jei;

/**
 * Legacy bridge kept for binary/source compatibility with MekanismJEI's constructor.
 *
 * <p>Mekanism now opts all of its recipe serializers into Fabric's native {@code RecipeSynchronization}.
 * Fabric sends those recipes alongside vanilla recipes and fires {@code ClientRecipeSynchronizedEvent},
 * which JEI already listens to natively to build its client-synced recipe map. No extra refresh or
 * manual event re-dispatch is needed (doing so would rebuild JEI's recipe registry twice).</p>
 */
public final class RecipeSyncNotifier {

    private RecipeSyncNotifier() {
    }

    /** No-op: native Fabric recipe synchronization already drives JEI's recipe updates. */
    public static void register() {
    }
}
