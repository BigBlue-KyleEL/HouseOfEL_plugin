package com.houseofel.weapons.engine;

import java.util.Locale;

/**
 * ducky's leek V2: every body clip there is (tools/weapons/leek_v2/clips.py; {@code leek_clips.txt} in the tests is what the
 * pack builder wrote). The number is what the held leek on Bedrock reads.
 */
public enum LeekClip {
    LEEK_READY(1, 39, true, true), LEEK_IDLE(2, 156, true, false), LEEK_WALK(3, 39, true, false), LEEK_RUN(4, 39, true, false),
    AURA_READY(5, 78, true, true), AURA_IDLE(6, 156, true, false), AURA_WALK(7, 39, true, false), AURA_RUN(8, 39, true, false),
    TO_AURA(9, 78, false, true), TO_LEEK(10, 58, false, true),
    NOTE_TAP_A(11, 16, false, true), NOTE_TAP_B(12, 16, false, true),
    NOTE_SOLO_IN(13, 6, false, true), NOTE_SOLO(14, 39, true, true), NOTE_SOLO_OUT(15, 18, false, true),
    NOTE_JET_IN(16, 5, false, false), NOTE_JET(17, 39, true, false), NOTE_JET_OUT(18, 30, false, false), NOTE_PUSH(19, 30, false, false),
    SONIC_HOP1_R(20, 12, false, false), SONIC_HOP1_L(21, 12, false, false), SONIC_HOP2_R(22, 12, false, false),
    SONIC_HOP2_L(23, 12, false, false), SONIC_HOP3_R(24, 12, false, false), SONIC_HOP3_L(25, 12, false, false),
    SONIC_FLIP(26, 12, false, false), SONIC_STOP(27, 26, false, false),
    CHOP_STANCE(28, 78, false, false), CHOP_HURT_1(29, 11, false, false), CHOP_HURT_2(30, 15, false, false),
    CHOP_HURT_3(31, 17, false, false), CHOP_SWING(32, 58, false, true),
    NOTE_JET_FALL(33, 39, true, false), NOTE_JET_LAND(34, 19, false, false),
    RETURN_39(35, 78, false, true), PEARL_THROW(36, 16, false, true), PEARL_LAND(37, 30, false, true), ENCORE(38, 58, false, true);

    /** The tick of both mode-switch clips on which the leek flashes and is the other one. */
    public static final int SWAP = 40;

    public final int id, ticks;
    /** Plays on and on / also exists without legs, for when his own are busy. */
    public final boolean loop, up;

    LeekClip(int id, int ticks, boolean loop, boolean up) {
        this.id = id;
        this.ticks = ticks;
        this.loop = loop;
        this.up = up;
    }

    public String clip() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Waits on its last frame for whatever comes next, instead of ending. */
    public boolean holds() {
        return this == CHOP_STANCE || this == PEARL_THROW || this == NOTE_SOLO_IN || this == NOTE_JET_IN || name().startsWith("SONIC_") && this != SONIC_STOP;
    }

    /** What he does when he does nothing: standing, playing about after a while, walking, running. */
    public static LeekClip carry(boolean aura, boolean moving, boolean sprinting, boolean bored) {
        if (moving) return sprinting ? aura ? AURA_RUN : LEEK_RUN : aura ? AURA_WALK : LEEK_WALK;
        return bored ? aura ? AURA_IDLE : LEEK_IDLE : aura ? AURA_READY : LEEK_READY;
    }

    /** The number on his Bedrock player: which clip, a counter so that the same one can start again, how late it is. */
    public static int mark(LeekClip clip, int seq, int late) {
        return clip == null ? 0 : clip.id + 64 * (seq & 3) + 256 * Math.max(0, Math.min(late, 4000));
    }

    /** A loop is sent again this often (ticks), always at the end of a round, for whoever came into sight since. */
    public int again() {
        return ticks * Math.max(1, (int) Math.ceil(78.0 / ticks));
    }
}
