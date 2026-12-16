package com.bottomlessbag;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.ValueIOSerializable;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** Unlimited storage: one entry per distinct item (including its components), each with a long count. */
public class BagData implements ValueIOSerializable {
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
    private final List<Dynamic<?>> unreadable = new ArrayList<>();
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

    private record Stored(ItemStack item, long count, long added) {
        static final Codec<Stored> CODEC = RecordCodecBuilder.create(i -> i.group(
                ItemStack.CODEC.fieldOf("item").forGetter(Stored::item),
                Codec.LONG.fieldOf("count").forGetter(Stored::count),
                Codec.LONG.optionalFieldOf("added", 0L).forGetter(Stored::added)).apply(i, Stored::new));
    }

    /** An entry, or the raw data of one that no longer loads. */
    private static final Codec<List<Either<Stored, Dynamic<?>>>> ENTRIES =
            Codec.either(Stored.CODEC, Codec.PASSTHROUGH).listOf();

    @Override
    public void serialize(ValueOutput output) {
        List<Either<Stored, Dynamic<?>>> list = new ArrayList<>();
        for (Entry entry : entries) list.add(Either.left(new Stored(entry.item, entry.count, entry.added)));
        for (Dynamic<?> raw : unreadable) list.add(Either.right(raw));
        output.store("entries", ENTRIES, list);
        output.store("favorites", ItemStack.CODEC.listOf(), favorites);
    }

    @Override
    public void deserialize(ValueInput input) {
        entries.clear();
        unreadable.clear();
        favorites.clear();
        lastAdded = 0;
        input.read("favorites", ItemStack.CODEC.listOf()).ifPresent(favorites::addAll);
        for (var either : input.read("entries", ENTRIES).orElse(List.of())) {
            either.ifRight(unreadable::add).ifLeft(stored -> {
                Entry entry = new Entry(stored.item(), stored.count());
                entry.added = stored.added();
                lastAdded = Math.max(lastAdded, entry.added);
                entries.add(entry);
            });
        }
        dirty = true;
    }
}
