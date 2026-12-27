package mekanism.common.network.to_server.qio;

import io.netty.buffer.ByteBuf;
import it.unimi.dsi.fastutil.bytes.Byte2ObjectArrayMap;
import it.unimi.dsi.fastutil.bytes.Byte2ObjectMap;
import it.unimi.dsi.fastutil.bytes.Byte2ObjectMaps;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import mekanism.common.Mekanism;
import mekanism.common.content.qio.QIOCraftingTransferHelper.SingularItemTypeSource;
import mekanism.common.content.qio.QIOCraftingWindow;
import mekanism.common.content.qio.QIOServerCraftingTransferHandler;
import mekanism.common.inventory.container.QIOItemViewerContainer;
import mekanism.common.network.IMekanismPacket;
import mekanism.common.network.to_client.PacketRecipeTransferResult;
import mekanism.common.recipe.MekanismRecipeType;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import io.github.joelyeen.mekanismfabric.compat.network.IPayloadContext;

//Note: While our logic is not dependent on knowing about transferMultiple, we make use of it for encoding and decoding
// as when it is false we can reduce how many bytes the packet is by a good amount by making assumptions about the sizes of things
public record PacketQIOFillCraftingWindow(ResourceKey<Recipe<?>> recipeID, boolean transferMultiple, boolean rejectToInventory,
                                          Byte2ObjectMap<List<SingularItemTypeSource>> sources, int transferId) implements IMekanismPacket {

    public static final CustomPacketPayload.Type<PacketQIOFillCraftingWindow> TYPE = new CustomPacketPayload.Type<>(Mekanism.rl("fill_qio"));
    private static final int MAX_TARGET_SLOTS = QIOCraftingWindow.SLOTS_PER_WINDOW;
    private static final int MAX_SOURCE_SLOT = MAX_TARGET_SLOTS + 36 - 1;//Crafting grid + hotbar + main inventory
    private static final int MAX_SUB_SOURCES = 1;//The current protocol always transfers each target from one source
    private static final int MAX_TRANSFER_COUNT = MAX_TARGET_SLOTS * Item.ABSOLUTE_MAX_STACK_SIZE;
    private static final StreamCodec<ByteBuf, ResourceKey<Recipe<?>>> RECIPE_ID_CODEC = ResourceKey.streamCodec(Registries.RECIPE);
    public static final StreamCodec<ByteBuf, PacketQIOFillCraftingWindow> STREAM_CODEC = StreamCodec.ofMember(PacketQIOFillCraftingWindow::write, PacketQIOFillCraftingWindow::decode);

    public PacketQIOFillCraftingWindow(ResourceKey<Recipe<?>> recipeID, boolean transferMultiple, boolean rejectToInventory,
          Byte2ObjectMap<List<SingularItemTypeSource>> sources) {
        this(recipeID, transferMultiple, rejectToInventory, sources, -1);
    }

    @Override
    public CustomPacketPayload.Type<PacketQIOFillCraftingWindow> type() {
        return TYPE;
    }

    @Override
    public void handle(IPayloadContext context) {
        boolean successful = false;
        try {
            successful = tryTransfer(context.player());
        } finally {
            if (transferId != -1) {
                context.reply(new PacketRecipeTransferResult(transferId, successful));
            }
        }
    }

    private boolean tryTransfer(Player player) {
        if (player.containerMenu instanceof QIOItemViewerContainer container) {
            byte selectedCraftingGrid = container.getSelectedCraftingGrid(player.getUUID());
            if (selectedCraftingGrid == -1) {
                Mekanism.logger.warn("Received transfer request from: {}, but they do not currently have a crafting window open.", player);
            } else {
                RecipeHolder<?> recipeHolder = MekanismRecipeType.byKey(player.level(), recipeID);
                if (recipeHolder != null) {
                    Recipe<?> recipe = recipeHolder.value();
                    if (recipe instanceof CraftingRecipe craftingRecipe) {
                        return QIOServerCraftingTransferHandler.tryTransfer(container, selectedCraftingGrid, rejectToInventory, player, recipeID.identifier(), craftingRecipe, sources);
                    } else {
                        Mekanism.logger.warn("Received transfer request from: {}, but the type ({}) of the specified recipe was not a crafting recipe.",
                              player, recipe.getClass());
                    }
                } else {
                    Mekanism.logger.warn("Received transfer request from: {}, but could not find specified recipe.", player);
                }
            }
        }
        return false;
    }

    private void write(ByteBuf buffer) {
        RECIPE_ID_CODEC.encode(buffer, recipeID);
        buffer.writeBoolean(transferMultiple);
        buffer.writeBoolean(rejectToInventory);
        //Cast to byte as this should always be at most 9
        buffer.writeByte((byte) sources.size());
        for (ObjectIterator<Byte2ObjectMap.Entry<List<SingularItemTypeSource>>> iterator = Byte2ObjectMaps.fastIterator(sources); iterator.hasNext(); ) {
            Byte2ObjectMap.Entry<List<SingularItemTypeSource>> entry = iterator.next();
            //Target Slot
            buffer.writeByte(entry.getByteKey());
            //Source slot
            List<SingularItemTypeSource> slotSources = entry.getValue();
            if (transferMultiple) {
                //We "cheat" by only writing the list size if we are transferring as many items as possible as
                // the list will always be of size one
                ByteBufCodecs.VAR_INT.encode(buffer, slotSources.size());
            }
            for (SingularItemTypeSource source : slotSources) {
                byte sourceSlot = source.getSlot();
                //We "cheat" here by just writing the source slot regardless of if we are in the crafting window, main inventory, or QIO
                // as then we can use the not a valid value as indication that we have a UUID following for QIO source, and otherwise we
                // get away with not having to write some sort of identifier for which type of data we are transferring
                buffer.writeByte(sourceSlot);
                if (transferMultiple) {
                    //We "cheat" by only writing the amount used if we are transferring as many items as possible as
                    // this will always just be one
                    ByteBufCodecs.VAR_INT.encode(buffer, source.getUsed());
                }
                if (sourceSlot == -1) {
                    //If we don't actually have a source slot, that means we need to write the UUID
                    // as it is being transferred out of the QIO
                    UUID qioSource = source.getQioSource();
                    if (qioSource == null) {
                        throw new IllegalStateException("Invalid QIO crafting window transfer source.");
                    }
                    UUIDUtil.STREAM_CODEC.encode(buffer, qioSource);
                }
            }
        }
        ByteBufCodecs.INT.encode(buffer, transferId);
    }

    private static PacketQIOFillCraftingWindow decode(ByteBuf buffer) {
        ResourceKey<Recipe<?>> recipeID = RECIPE_ID_CODEC.decode(buffer);
        boolean transferMultiple = buffer.readBoolean();
        boolean rejectToInventory = buffer.readBoolean();
        int slotCount = buffer.readUnsignedByte();
        if (slotCount > MAX_TARGET_SLOTS) {
            throw invalidPacket("too many target slots: " + slotCount);
        }
        Byte2ObjectMap<List<SingularItemTypeSource>> sources = new Byte2ObjectArrayMap<>(slotCount);
        for (int slot = 0; slot < slotCount; slot++) {
            int targetSlot = buffer.readUnsignedByte();
            if (targetSlot >= MAX_TARGET_SLOTS || sources.containsKey((byte) targetSlot)) {
                throw invalidPacket("invalid or duplicate target slot: " + targetSlot);
            }
            int subSourceCount = transferMultiple ? ByteBufCodecs.VAR_INT.decode(buffer) : 1;
            if (subSourceCount != MAX_SUB_SOURCES) {
                throw invalidPacket("invalid sub-source count: " + subSourceCount);
            }
            List<SingularItemTypeSource> slotSources = new ArrayList<>(MAX_SUB_SOURCES);
            for (int i = 0; i < subSourceCount; i++) {
                int sourceSlot = buffer.readByte();
                if (sourceSlot < -1 || sourceSlot > MAX_SOURCE_SLOT) {
                    throw invalidPacket("invalid source slot: " + sourceSlot);
                }
                int count = transferMultiple ? ByteBufCodecs.VAR_INT.decode(buffer) : 1;
                if (count <= 0 || count > MAX_TRANSFER_COUNT) {
                    throw invalidPacket("invalid transfer count: " + count);
                }
                if (sourceSlot == -1) {
                    slotSources.add(new SingularItemTypeSource(UUIDUtil.STREAM_CODEC.decode(buffer), count));
                } else {
                    slotSources.add(new SingularItemTypeSource((byte) sourceSlot, count));
                }
            }
            sources.put((byte) targetSlot, slotSources);
        }
        int transferId = ByteBufCodecs.INT.decode(buffer);
        if (buffer.readableBytes() != 0) {
            throw invalidPacket("unexpected trailing bytes: " + buffer.readableBytes());
        }
        return new PacketQIOFillCraftingWindow(recipeID, transferMultiple, rejectToInventory, sources, transferId);
    }

    private static IllegalArgumentException invalidPacket(String reason) {
        return new IllegalArgumentException("Invalid QIO crafting transfer packet: " + reason);
    }
}
