package com.houseofel.weapons.engine;

/** Everything the weapon engine remembers about one player (Java side only; Denizen never stores weapon state). */
public final class PlayerWeaponState {
    public final ClickDebouncer input = new ClickDebouncer();
    public final SwingClock swings = new SwingClock();
    public final Cooldowns cooldowns = new Cooldowns();
    /** Bedrock skill-button presses (reserved hotbar slot, preview). */
    public final SkillSlot.Debounce skillPress = new SkillSlot.Debounce();
    public final UmbraMeter umbra;

    public PlayerWeaponState(double umbra) {
        this.umbra = new UmbraMeter(umbra);
    }
}
