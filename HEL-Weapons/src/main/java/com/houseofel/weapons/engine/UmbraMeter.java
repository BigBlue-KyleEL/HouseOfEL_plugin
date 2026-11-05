package com.houseofel.weapons.engine;

/** miriyoku's Umbra (0..max). A decimal, so small per-mob gains (0.5) and drains add up exactly. */
public final class UmbraMeter {
    private double value;

    public UmbraMeter(double value) {
        this.value = Math.max(0, value);
    }

    public double value() {
        return value;
    }

    /** What the HUD shows (whole Umbra, rounded down). */
    public int shown() {
        return (int) Math.floor(value + 1e-9);
    }

    /** @return how much was actually added (0 at the cap; negative amounts drain). */
    public double gain(double amount, double max) {
        double before = value;
        value = Math.max(0, Math.min(max, value + amount));
        return value - before;
    }

    public void set(double v, double max) {
        value = Math.max(0, Math.min(max, v));
    }
}
