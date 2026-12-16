package com.bottomlessbag.mixin;

import com.bottomlessbag.BagData;
import com.bottomlessbag.BagHolder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Stores the bag in the player's save data and carries it over to the new player after death. */
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin implements BagHolder {
    @Unique
    private BagData bottomlessbag$bag = new BagData();

    @Override
    public BagData bottomlessbag$getBag() {
        return bottomlessbag$bag;
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void bottomlessbag$save(CompoundTag tag, CallbackInfo info) {
        tag.put("bottomlessbag", bottomlessbag$bag.serializeNBT(((ServerPlayer) (Object) this).registryAccess()));
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void bottomlessbag$load(CompoundTag tag, CallbackInfo info) {
        bottomlessbag$bag.deserializeNBT(((ServerPlayer) (Object) this).registryAccess(), tag.getCompound("bottomlessbag"));
    }

    @Inject(method = "restoreFrom", at = @At("TAIL"))
    private void bottomlessbag$keep(ServerPlayer old, boolean keepEverything, CallbackInfo info) {
        bottomlessbag$bag = ((BagHolder) old).bottomlessbag$getBag();
        bottomlessbag$bag.markDirty();
    }
}
