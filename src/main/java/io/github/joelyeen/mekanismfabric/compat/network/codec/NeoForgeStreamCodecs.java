package io.github.joelyeen.mekanismfabric.compat.network.codec;

import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;
import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** Additional stream codecs matching NeoForge's stream codec helpers. */
public final class NeoForgeStreamCodecs {

    private NeoForgeStreamCodecs() {
    }

    /** A stream codec whose delegate is created lazily on first use (thread-safe double-checked locking). */
    public static <B, V> StreamCodec<B, V> lazy(Supplier<? extends StreamCodec<B, V>> supplier) {
        Objects.requireNonNull(supplier, "supplier");
        return new StreamCodec<>() {
            private volatile StreamCodec<B, V> delegate;

            private StreamCodec<B, V> delegate() {
                StreamCodec<B, V> codec = delegate;
                if (codec == null) {
                    synchronized (this) {
                        codec = delegate;
                        if (codec == null) {
                            codec = Objects.requireNonNull(supplier.get(), "Lazy codec supplier returned null");
                            delegate = codec;
                        }
                    }
                }
                return codec;
            }

            @Override
            public V decode(B buf) {
                return delegate().decode(buf);
            }

            @Override
            public void encode(B buf, V value) {
                delegate().encode(buf, value);
            }
        };
    }

    /** Writes an enum as its ordinal (VAR_INT). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <B extends ByteBuf, E extends Enum<E>> StreamCodec<B, E> enumCodec(Class<E> enumClass) {
        return (StreamCodec) enumCodecInternal(enumClass);
    }

    private static <E extends Enum<E>> StreamCodec<ByteBuf, E> enumCodecInternal(Class<E> enumClass) {
        E[] constants = enumClass.getEnumConstants();
        Objects.requireNonNull(constants, () -> enumClass.getName() + " is not an enum class");
        return new StreamCodec<>() {
            @Override
            public E decode(ByteBuf buf) {
                int ordinal = ByteBufCodecs.VAR_INT.decode(buf);
                if (ordinal < 0 || ordinal >= constants.length) {
                    throw new DecoderException("Invalid ordinal " + ordinal + " for enum " + enumClass.getName());
                }
                return constants[ordinal];
            }

            @Override
            public void encode(ByteBuf buf, E value) {
                ByteBufCodecs.VAR_INT.encode(buf, value.ordinal());
            }
        };
    }
}
