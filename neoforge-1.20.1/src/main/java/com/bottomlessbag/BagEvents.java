package com.bottomlessbag;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = BottomlessBag.ID)
public final class BagEvents {
    @SubscribeEvent
    static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player) onTick(player);
    }

    // The client forgets the bag on these, so send it again.
    @SubscribeEvent
    static void login(PlayerEvent.PlayerLoggedInEvent event) { resend(event); }

    @SubscribeEvent
    static void respawn(PlayerEvent.PlayerRespawnEvent event) { resend(event); }

    @SubscribeEvent
    static void dimension(PlayerEvent.PlayerChangedDimensionEvent event) { resend(event); }

    private static void resend(PlayerEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) BagCapability.get(player).markDirty();
    }

    /**
     * Everything that lands outside the hotbar (pickups, crafting results, /give) moves into the bag.
     * Paused while a chest or other container is open, so those screens keep working.
     */
    private static void onTick(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator() || player.isCreative()) return;

        BagData bag = BagCapability.get(player);
        if (player.containerMenu == player.inventoryMenu) {
            Inventory inventory = player.getInventory();
            for (int i = Inventory.getSelectionSize(); i < inventory.items.size(); i++) {
                ItemStack stack = inventory.items.get(i);
                if (stack.isEmpty()) continue;
                bag.add(stack);
                inventory.items.set(i, ItemStack.EMPTY);
            }
        }
        if (bag.consumeDirty()) BagNetwork.sync(player);
    }
}
