package io.github.joelyeen.mekanismfabric.compat.attachment.inject;

import io.github.joelyeen.mekanismfabric.compat.attachment.AttachmentType;
import java.util.Optional;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.impl.attachment.AttachmentTargetImpl;
import net.fabricmc.fabric.impl.attachment.sync.AttachmentChange;
import org.jspecify.annotations.Nullable;

/**
 * Thin facade over Fabric's {@link AttachmentTarget}, injected into Level, BlockEntity, Entity and ChunkAccess so ported
 * code can call {@code getData}/{@code setData}/{@code removeData} directly. All values are stored natively by Fabric's
 * data attachment system (including NBT persistence and automatic network sync where declared).
 */
public interface IAttachmentHolder {

    private AttachmentTarget attachmentTarget() {
        if (this instanceof AttachmentTarget target) {
            return target;
        }
        throw new UnsupportedOperationException(getClass().getName() + " does not support data attachments");
    }

    /**
     * Forces immediate re-sync of a synced attachment to tracking players, even after an in-place mutation of the value.
     * Safe no-op on the client side or for attachment types that are not marked syncable.
     */
    default <T> void syncData(Supplier<? extends AttachmentType<T>> type) {
        net.fabricmc.fabric.api.attachment.v1.AttachmentType<T> fabricType = type.get().fabric();
        if (!fabricType.isSynced()) {
            return;
        }
        AttachmentTarget target = attachmentTarget();
        if (target instanceof AttachmentTargetImpl impl && impl.fabric_shouldTryToSync()) {
            T current = target.getAttachedOrCreate(fabricType);
            try {
                AttachmentChange change = new AttachmentChange(impl.fabric_getSyncTargetInfo(), fabricType, current);
                impl.fabric_syncChange(fabricType, change);
            } finally {
                // Also marks block entities and chunks dirty for persistence and deferred chunk sync.
                impl.fabric_markChanged(fabricType);
            }
        }
    }

    default <T> T getData(Supplier<? extends AttachmentType<T>> type) {
        return getData(type.get());
    }

    default <T> T getData(AttachmentType<T> type) {
        return attachmentTarget().getAttachedOrCreate(type.fabric());
    }

    default <T> @Nullable T getExistingDataOrNull(Supplier<? extends AttachmentType<T>> type) {
        return getExistingDataOrNull(type.get());
    }

    default <T> @Nullable T getExistingDataOrNull(AttachmentType<T> type) {
        return attachmentTarget().getAttached(type.fabric());
    }

    default <T> Optional<T> getExistingData(Supplier<? extends AttachmentType<T>> type) {
        return Optional.ofNullable(getExistingDataOrNull(type.get()));
    }

    default <T> boolean hasData(Supplier<? extends AttachmentType<T>> type) {
        return hasData(type.get());
    }

    default <T> boolean hasData(AttachmentType<T> type) {
        return attachmentTarget().hasAttached(type.fabric());
    }

    default <T> @Nullable T setData(Supplier<? extends AttachmentType<T>> type, T data) {
        return setData(type.get(), data);
    }

    default <T> @Nullable T setData(AttachmentType<T> type, T data) {
        return attachmentTarget().setAttached(type.fabric(), data);
    }

    default <T> @Nullable T removeData(Supplier<? extends AttachmentType<T>> type) {
        return removeData(type.get());
    }

    default <T> @Nullable T removeData(AttachmentType<T> type) {
        return attachmentTarget().removeAttached(type.fabric());
    }
}
