package com.bottomlessbag.client;

/** Tells a click from a hold: a quick release does one thing, holding or dragging picks the item up. */
final class Hold {
    private static final long HOLD_MILLIS = 220;
    private static final double DRAG_DISTANCE = 4;

    private final Object origin;
    private final Runnable click, pickUp;
    private final double startX, startY;
    private final long since = System.currentTimeMillis();
    private boolean pickedUp;

    Hold(Object origin, double x, double y, Runnable click, Runnable pickUp) {
        this.origin = origin;
        this.startX = x;
        this.startY = y;
        this.click = click;
        this.pickUp = pickUp;
    }

    /** Called every frame with the mouse position. */
    void update(double x, double y) {
        if (!pickedUp && (System.currentTimeMillis() - since >= HOLD_MILLIS
                || Math.hypot(x - startX, y - startY) > DRAG_DISTANCE)) {
            pickedUp = true;
            pickUp.run();
        }
    }

    /** Ends the press. Returns true if the item had been picked up, false if it was a plain click. */
    boolean release() {
        if (!pickedUp) click.run();
        return pickedUp;
    }

    /** Whether this press started on the given cell or slot. */
    boolean startedOn(Object place) { return origin.equals(place); }
}
