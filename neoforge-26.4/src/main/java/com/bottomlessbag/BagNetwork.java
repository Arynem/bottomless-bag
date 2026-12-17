package com.bottomlessbag;

import com.bottomlessbag.client.ClientBag;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class BagNetwork {
    /** The bag is sent in pieces so a huge one never exceeds the packet size limit. */
    private static final int CHUNK = 100;

    public record Line(ItemStack item, long count, long added, boolean favorite) {
        static final StreamCodec<RegistryFriendlyByteBuf, Line> CODEC = StreamCodec.composite(
                ItemStack.STREAM_CODEC, Line::item,
                ByteBufCodecs.VAR_LONG, Line::count,
                ByteBufCodecs.VAR_LONG, Line::added,
                ByteBufCodecs.BOOL, Line::favorite,
                Line::new);
    }

    public record Sync(boolean reset, List<Line> lines) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = payloadType("sync");
        static final StreamCodec<RegistryFriendlyByteBuf, Sync> CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, Sync::reset,
                Line.CODEC.apply(ByteBufCodecs.list()), Sync::lines,
                Sync::new);

        @Override
        public Type<Sync> type() { return TYPE; }
    }

    public enum Kind { TO_HOTBAR, WEAR, DROP, STORE_HOTBAR, TAKE_OFF, QUICK_HOTBAR, FAVORITE, PICKUP, STORE_CARRIED }

    /**
     * A request from the client. {@code item} only says which bag entry is meant; the server never
     * creates items from it. {@code slot} is a hotbar index, or an EquipmentSlot ordinal for TAKE_OFF.
     */
    public record Action(int kind, int slot, ItemStack item) implements CustomPacketPayload {
        public static final Type<Action> TYPE = payloadType("action");
        static final StreamCodec<RegistryFriendlyByteBuf, Action> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Action::kind,
                ByteBufCodecs.VAR_INT, Action::slot,
                ItemStack.OPTIONAL_STREAM_CODEC, Action::item,
                Action::new);

        public Action(Kind kind, int slot, ItemStack item) { this(kind.ordinal(), slot, item); }

        @Override
        public Type<Action> type() { return TYPE; }
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> payloadType(String path) {
        return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(BottomlessBag.ID, path));
    }

    static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToClient(Sync.TYPE, Sync.CODEC, (packet, context) -> ClientBag.accept(packet));
        registrar.playToServer(Action.TYPE, Action.CODEC, BagNetwork::handle);
    }

    static void sync(ServerPlayer player) {
        List<Line> lines = new ArrayList<>();
        BagData bag = player.getData(BottomlessBag.BAG);
        for (BagData.Entry e : bag.entries()) {
            lines.add(new Line(e.item(), e.count(), e.added(), bag.isFavorite(e.item())));
        }
        int from = 0;
        do {
            int to = Math.min(from + CHUNK, lines.size());
            PacketDistributor.sendToPlayer(player, new Sync(from == 0, List.copyOf(lines.subList(from, to))));
            from = to;
        } while (from < lines.size());
    }

    private static void handle(Action action, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) return;
        if (!player.isAlive() || player.isSpectator() || player.isCreative()) return;
        // Any container may be open, but only one the player can really still use.
        if (!player.containerMenu.stillValid(player)) return;
        if (action.kind() < 0 || action.kind() >= Kind.values().length) return;

        BagData bag = player.getData(BottomlessBag.BAG);
        Inventory inventory = player.getInventory();
        int slot = action.slot();

        switch (Kind.values()[action.kind()]) {
            case TO_HOTBAR -> {
                if (!Inventory.isHotbarSlot(slot)) return;
                ItemStack taken = bag.takeStack(action.item());
                if (taken.isEmpty()) return;
                bag.add(inventory.getItem(slot));
                inventory.setItem(slot, taken);
            }
            case WEAR -> {
                ItemStack taken = bag.takeStack(action.item());
                if (taken.isEmpty()) return;
                EquipmentSlot target = player.getEquipmentSlotForItem(taken);
                ItemStack old = player.getItemBySlot(target);
                if (target == EquipmentSlot.MAINHAND || !taken.canEquip(target, player) || isBound(old)) {
                    bag.add(taken);
                    return;
                }
                // Armor is worn one at a time; anything extra goes straight back.
                ItemStack worn = target.isArmor() ? taken.split(1) : taken;
                if (worn != taken) bag.add(taken);
                bag.add(old);
                player.setItemSlot(target, worn);
            }
            case QUICK_HOTBAR -> {
                ItemStack taken = bag.takeStack(action.item());
                if (taken.isEmpty()) return;
                // The held slot if it's free, else the first free one, else swap with the held item.
                int target = inventory.getSelectedSlot();
                if (!inventory.getItem(target).isEmpty()) {
                    for (int i = 0; i < Inventory.getSelectionSize(); i++) {
                        if (inventory.getItem(i).isEmpty()) {
                            target = i;
                            break;
                        }
                    }
                }
                bag.add(inventory.getItem(target));
                inventory.setItem(target, taken);
            }
            case FAVORITE -> bag.toggleFavorite(action.item());
            case DROP -> {
                ItemStack taken = bag.takeStack(action.item());
                if (!taken.isEmpty()) player.drop(taken, true, net.minecraft.util.Prediction.SERVER_ONLY);
            }
            case STORE_HOTBAR -> {
                if (!Inventory.isHotbarSlot(slot)) return;
                bag.add(inventory.getItem(slot));
                inventory.setItem(slot, ItemStack.EMPTY);
            }
            case TAKE_OFF -> {
                if (slot < 0 || slot >= EquipmentSlot.values().length) return;
                EquipmentSlot target = EquipmentSlot.values()[slot];
                if (!target.isArmor() && target != EquipmentSlot.OFFHAND) return;
                ItemStack old = player.getItemBySlot(target);
                if (isBound(old)) return;
                bag.add(old);
                player.setItemSlot(target, ItemStack.EMPTY);
            }
            case PICKUP -> {
                if (!player.containerMenu.getCarried().isEmpty()) return;
                ItemStack taken = bag.takeStack(action.item());
                if (!taken.isEmpty()) player.containerMenu.setCarried(taken);
            }
            case STORE_CARRIED -> {
                bag.add(player.containerMenu.getCarried());
                player.containerMenu.setCarried(ItemStack.EMPTY);
            }
        }
        player.containerMenu.broadcastChanges();
    }

    private static boolean isBound(ItemStack stack) {
        return EnchantmentHelper.has(stack, EnchantmentEffectComponents.PREVENT_ARMOR_CHANGE);
    }
}
