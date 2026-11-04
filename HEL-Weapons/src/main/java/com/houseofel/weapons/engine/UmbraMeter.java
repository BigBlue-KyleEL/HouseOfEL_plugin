package com.houseofel.weapons.engine;

/** miriyoku's Umbra (0..max). Gained per swing that lands at least one hit. */
public final class UmbraMeter {
    private int value;

    public UmbraMeter(int value) {
        this.value = Math.max(0, value);
    }

    public int value() {
        return value;
    }

    /** @return how much was actually added (0 at the cap). */
    public int gain(int amount, int max) {
        int before = value;
        value = Math.max(0, Math.min(max, value + amount));
        return value - before;
    }

    public void set(int v, int max) {
        value = Math.max(0, Math.min(max, v));
    }
}
