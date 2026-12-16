package com.bottomlessbag.client;

import com.bottomlessbag.BagNetwork;
import java.util.ArrayList;
import java.util.List;

/** The client's copy of the bag. Holds no client-only types, so servers can load it safely. */
public final class ClientBag {
    private static final List<BagNetwork.Line> LINES = new ArrayList<>();

    public static void accept(BagNetwork.Sync packet) {
        if (packet.reset()) LINES.clear();
        LINES.addAll(packet.lines());
    }

    public static List<BagNetwork.Line> lines() { return LINES; }

    public static void clear() { LINES.clear(); }
}
