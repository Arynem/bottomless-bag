package com.bottomlessbag;

import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(BottomlessBag.ID)
public class BottomlessBag {
    public static final String ID = "bottomlessbag";

    public BottomlessBag() {
        FMLJavaModLoadingContext.get().getModEventBus().addListener(BagCapability::register);
        BagNetwork.register();
    }
}
