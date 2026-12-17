package com.bottomlessbag;

import com.bottomlessbag.client.ClientBag;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import net.minecraft.network.FriendlyByteBuf;

public final class BagNetwork {
    /** The bag is sent in pieces so a huge one never exceeds the packet size limit. */
    private static final int CHUNK = 100;

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(BottomlessBag.ID, "main"), () -> "1", "1"::equals, "1"::equals);

    public record Line(ItemStack item, long count, long added, boolean favorite) {
        void write(FriendlyByteBuf buf) {
            buf.writeItem(item);
            buf.writeVarLong(count);
            buf.writeVarLong(added);
            buf.writeBoolean(favorite);
        }

        static Line read(FriendlyByteBuf buf) {
            return new Line(buf.readItem(), buf.readVarLong(), buf.readVarLong(), buf.readBoolean());
        }
    }

    public record Sync(boolean reset, List<Line> lines) {
        public static Sync read(FriendlyByteBuf buf) {
            return new Sync(buf.readBoolean(), buf.readList(Line::read));
        }

        void write(FriendlyByteBuf buf) {
            buf.writeBoolean(reset);
            buf.writeCollection(lines, (b, line) -> line.write(b));
        }
    }

    public enum Kind { TO_HOTBAR, WEAR, DROP, STORE_HOTBAR, TAKE_OFF, QUICK_HOTBAR, FAVORITE, PICKUP, STORE_CARRIED }

    /**
     * A request from the client. {@code item} only says which bag entry is meant; the server never
     * creates items from it. {@code slot} is a hotbar index, or an EquipmentSlot ordinal for TAKE_OFF.
     */
    public record Action(int kind, int slot, ItemStack item) {
        public Action(Kind kind, int slot, ItemStack item) { this(kind.ordinal(), slot, item); }

        static Action read(FriendlyByteBuf buf) {
            return new Action(buf.readVarInt(), buf.readVarInt(), buf.readItem());
        }

        void write(FriendlyByteBuf buf) {
            buf.writeVarInt(kind);
            buf.writeVarInt(slot);
            buf.writeItem(item);
        }
    }

    static void register() {
        CHANNEL.registerMessage(0, Sync.class, Sync::write, Sync::read, (packet, context) -> {
            context.get().enqueueWork(() -> ClientBag.accept(packet));
            context.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(1, Action.class, Action::write, Action::read, (action, context) -> {
            ServerPlayer player = context.get().getSender();
            context.get().enqueueWork(() -> { if (player != null) handle(action, player); });
            context.get().setPacketHandled(true);
        });
    }

    static void sync(ServerPlayer player) {
        List<Line> lines = new ArrayList<>();
        BagData bag = BagCapability.get(player);
        for (BagData.Entry e : bag.entries()) {
            lines.add(new Line(e.item(), e.count(), e.added(), bag.isFavorite(e.item())));
        }
        int from = 0;
        do {
            int to = Math.min(from + CHUNK, lines.size());
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                    new Sync(from == 0, List.copyOf(lines.subList(from, to))));
            from = to;
        } while (from < lines.size());
    }

    private static void handle(Action action, ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator() || player.isCreative()) return;
        // Any container may be open, but only one the player can really still use.
        if (!player.containerMenu.stillValid(player)) return;
        if (action.kind() < 0 || action.kind() >= Kind.values().length) return;

        BagData bag = BagCapability.get(player);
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
                int target = inventory.selected;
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
                if (!taken.isEmpty()) player.drop(taken, true);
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
        return EnchantmentHelper.hasBindingCurse(stack);
    }
}
