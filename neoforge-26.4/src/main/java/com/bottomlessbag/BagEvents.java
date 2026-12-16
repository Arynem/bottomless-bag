package com.bottomlessbag;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid = BottomlessBag.ID)
public final class BagEvents {
    /**
     * Everything that lands outside the hotbar (pickups, crafting results, /give) moves into the bag.
     * Paused while a chest or other container is open, so those screens keep working.
     */
    @SubscribeEvent
    static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!player.isAlive() || player.isSpectator() || player.isCreative()) return;

        BagData bag = player.getData(BottomlessBag.BAG);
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

    // The client forgets the bag on these, so send it again.
    @SubscribeEvent
    static void onLogin(PlayerEvent.PlayerLoggedInEvent event) { resend(event); }

    @SubscribeEvent
    static void onRespawn(PlayerEvent.PlayerRespawnEvent event) { resend(event); }

    @SubscribeEvent
    static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) { resend(event); }

    private static void resend(PlayerEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            player.getData(BottomlessBag.BAG).markDirty();
        }
    }
}
