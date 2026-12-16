package com.bottomlessbag;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

@Mod(BottomlessBag.ID)
public class BottomlessBag {
    public static final String ID = "bottomlessbag";

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, ID);

    /** The bag is kept on death: spilling an unlimited inventory would flood the world with items. */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<BagData>> BAG =
            ATTACHMENTS.register("bag", () -> AttachmentType.serializable(BagData::new).copyOnDeath().build());

    public BottomlessBag(IEventBus modBus) {
        ATTACHMENTS.register(modBus);
        modBus.addListener(BagNetwork::register);
    }
}
