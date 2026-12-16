package com.bottomlessbag.client;

import com.bottomlessbag.BagNetwork;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Builds the bag's tabs from the creative inventory's tabs, including ones added by other mods. */
public final class Categories {
    public record Category(Component name, ItemStack icon, Predicate<BagNetwork.Line> matches, boolean newestFirst) {
        private static Category of(Component name, ItemStack icon, Predicate<BagNetwork.Line> matches) {
            return new Category(name, icon, matches, false);
        }
    }

    public static List<Category> build(Minecraft minecraft) {
        var player = minecraft.player;
        CreativeModeTabs.tryRebuildTabContents(
                player.connection.enabledFeatures(),
                minecraft.options.operatorItemsTab().get() && player.canUseGameMasterBlocks(),
                player.getLevel().registryAccess());

        List<Category> result = new ArrayList<>();
        result.add(Category.of(Component.translatable("bottomlessbag.all"), new ItemStack(Items.BUNDLE), l -> true));
        result.add(Category.of(Component.translatable("bottomlessbag.favorites"), new ItemStack(Items.NETHER_STAR),
                BagNetwork.Line::favorite));
        result.add(new Category(Component.translatable("bottomlessbag.recent"), new ItemStack(Items.CLOCK),
                l -> true, true));
        Set<Item> listed = new HashSet<>();
        for (CreativeModeTab tab : CreativeModeTabs.tabs()) {
            if (tab.getType() != CreativeModeTab.Type.CATEGORY) continue;
            // Match by item so damaged or enchanted copies stay in their tab.
            Set<Item> items = new HashSet<>();
            for (ItemStack stack : tab.getDisplayItems()) items.add(stack.getItem());
            if (items.isEmpty()) continue;
            listed.addAll(items);
            result.add(Category.of(tab.getDisplayName(), tab.getIconItem(), l -> items.contains(l.item().getItem())));
        }
        result.add(Category.of(Component.translatable("bottomlessbag.other"), new ItemStack(Items.BARRIER),
                l -> !listed.contains(l.item().getItem())));
        return result;
    }
}
