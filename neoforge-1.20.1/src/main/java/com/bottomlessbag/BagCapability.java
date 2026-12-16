package com.bottomlessbag;

import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Stores the bag on the server player and carries it over after death. */
@Mod.EventBusSubscriber(modid = BottomlessBag.ID)
public final class BagCapability {
    private static final Capability<BagData> BAG = CapabilityManager.get(new CapabilityToken<>() {});

    static void register(RegisterCapabilitiesEvent event) {
        event.register(BagData.class);
    }

    public static BagData get(ServerPlayer player) {
        return player.getCapability(BAG).orElseThrow(() -> new IllegalStateException("Player has no bag"));
    }

    @SubscribeEvent
    static void attach(AttachCapabilitiesEvent<Entity> event) {
        if (!(event.getObject() instanceof ServerPlayer)) return;
        BagData data = new BagData();
        LazyOptional<BagData> holder = LazyOptional.of(() -> data);
        event.addCapability(new ResourceLocation(BottomlessBag.ID, "bag"), new ICapabilitySerializable<CompoundTag>() {
            @Override
            public <T> LazyOptional<T> getCapability(Capability<T> capability, Direction side) {
                return BAG.orEmpty(capability, holder);
            }

            @Override
            public CompoundTag serializeNBT() { return data.serializeNBT(); }

            @Override
            public void deserializeNBT(CompoundTag tag) { data.deserializeNBT(tag); }
        });
    }

    @SubscribeEvent
    static void clone(PlayerEvent.Clone event) {
        if (!(event.getOriginal() instanceof ServerPlayer old) || !(event.getEntity() instanceof ServerPlayer now)) return;
        old.reviveCaps();
        get(now).deserializeNBT(get(old).serializeNBT());
        old.invalidateCaps();
    }
}
