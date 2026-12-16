package com.bottomlessbag;

import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

public final class BagEvents {
    static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> server.getPlayerList().getPlayers().forEach(BagEvents::onTick));
        // The client forgets the bag on these, so send it again.
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> resend(handler.getPlayer()));
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, from, to) -> resend(player));
    }

    private static void resend(ServerPlayer player) {
        ((BagHolder) player).bottomlessbag$getBag().markDirty();
    }

    /**
     * Everything that lands outside the hotbar (pickups, crafting results, /give) moves into the bag.
     * Paused while a chest or other container is open, so those screens keep working.
     */
    private static void onTick(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator() || player.isCreative()) return;

        BagData bag = ((BagHolder) player).bottomlessbag$getBag();
        if (player.containerMenu == player.inventoryMenu) {
            Inventory inventory = player.getInventory();
            for (int i = Inventory.getSelectionSize(); i < inventory.getNonEquipmentItems().size(); i++) {
                ItemStack stack = inventory.getNonEquipmentItems().get(i);
                if (stack.isEmpty()) continue;
                bag.add(stack);
                inventory.getNonEquipmentItems().set(i, ItemStack.EMPTY);
            }
        }
        if (bag.consumeDirty()) BagNetwork.sync(player);
    }
}
