package com.bottomlessbag;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.INBTSerializable;

/** Unlimited storage: one entry per distinct item (including its components), each with a long count. */
public class BagData implements INBTSerializable<CompoundTag> {
    public static final class Entry {
        private final ItemStack item;
        private long count;
        /** Higher means it went into the bag more recently. */
        private long added;

        public Entry(ItemStack item, long count) {
            this.item = item.copyWithCount(1);
            this.count = count;
        }

        public ItemStack item() { return item; }
        public long count() { return count; }
        public long added() { return added; }
    }

    private final List<Entry> entries = new ArrayList<>();
    /** Entries that failed to load (for example from a removed mod). Saved back untouched. */
    private final ListTag unreadable = new ListTag();
    private boolean dirty = true;
    private long lastAdded;
    /** Kept apart from the entries, so a favorite is remembered after you run out of it. */
    private final List<ItemStack> favorites = new ArrayList<>();

    public boolean isFavorite(ItemStack stack) {
        ItemStack key = favoriteKey(stack);
        return favorites.stream().anyMatch(f -> ItemStack.isSameItemSameComponents(f, key));
    }

    public void toggleFavorite(ItemStack stack) {
        Entry entry = find(stack);
        if (entry == null) return;
        ItemStack key = favoriteKey(entry.item);
        if (!favorites.removeIf(f -> ItemStack.isSameItemSameComponents(f, key))) favorites.add(key);
        dirty = true;
    }

    /** Wear is ignored, so a tool stays a favorite as it gets damaged. */
    private static ItemStack favoriteKey(ItemStack stack) {
        ItemStack key = stack.copyWithCount(1);
        key.remove(DataComponents.DAMAGE);
        return key;
    }

    public List<Entry> entries() { return entries; }

    public void add(ItemStack stack) {
        if (stack.isEmpty()) return;
        Entry entry = find(stack);
        if (entry == null) {
            entry = new Entry(stack, stack.getCount());
            entries.add(entry);
        } else {
            entry.count += stack.getCount();
        }
        entry.added = ++lastAdded;
        dirty = true;
    }

    /** Removes up to one full stack of the given item. Returns EMPTY if the bag has none. */
    public ItemStack takeStack(ItemStack like) {
        Entry entry = find(like);
        if (entry == null) return ItemStack.EMPTY;
        int amount = (int) Math.min(entry.count, entry.item.getMaxStackSize());
        entry.count -= amount;
        if (entry.count <= 0) entries.remove(entry);
        dirty = true;
        return entry.item.copyWithCount(amount);
    }

    private Entry find(ItemStack stack) {
        for (Entry entry : entries) {
            if (ItemStack.isSameItemSameComponents(entry.item, stack)) return entry;
        }
        return null;
    }

    public void markDirty() { dirty = true; }

    public boolean consumeDirty() {
        boolean was = dirty;
        dirty = false;
        return was;
    }

    @Override
    public CompoundTag serializeNBT(HolderLookup.Provider provider) {
        ListTag list = new ListTag();
        for (Entry entry : entries) {
            CompoundTag tag = new CompoundTag();
            tag.put("item", entry.item.save(provider));
            tag.putLong("count", entry.count);
            tag.putLong("added", entry.added);
            list.add(tag);
        }
        for (Tag tag : unreadable) list.add(tag.copy());
        CompoundTag out = new CompoundTag();
        out.put("entries", list);
        ListTag favoriteList = new ListTag();
        for (ItemStack favorite : favorites) favoriteList.add(favorite.save(provider));
        out.put("favorites", favoriteList);
        return out;
    }

    @Override
    public void deserializeNBT(HolderLookup.Provider provider, CompoundTag nbt) {
        entries.clear();
        unreadable.clear();
        favorites.clear();
        lastAdded = 0;
        for (Tag raw : nbt.getList("favorites", Tag.TAG_COMPOUND)) {
            ItemStack.parse(provider, raw).ifPresent(favorites::add);
        }
        for (Tag raw : nbt.getList("entries", Tag.TAG_COMPOUND)) {
            CompoundTag tag = (CompoundTag) raw;
            Optional<ItemStack> item = ItemStack.parse(provider, tag.getCompound("item"));
            if (item.isEmpty()) {
                unreadable.add(tag.copy());
                continue;
            }
            Entry entry = new Entry(item.get(), tag.getLong("count"));
            entry.added = tag.getLong("added");
            lastAdded = Math.max(lastAdded, entry.added);
            entries.add(entry);
        }
        dirty = true;
    }
}
