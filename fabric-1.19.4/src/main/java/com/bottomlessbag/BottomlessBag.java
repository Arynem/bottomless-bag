package com.bottomlessbag;

import net.fabricmc.api.ModInitializer;

public class BottomlessBag implements ModInitializer {
    public static final String ID = "bottomlessbag";

    @Override
    public void onInitialize() {
        BagNetwork.register();
        BagEvents.register();
    }
}
