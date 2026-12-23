package com.houseofel.builder.visual;

import com.houseofel.builder.visual.GroundworkerWalk.Gait;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Tick-driven visual state only. Never touches the job or Citizens navigation; {@link LevelUpHold} does the holding. */
public final class GroundworkerAnimation {
    /** Where the shovel is while a clip plays. A clip never plays with the shovel in the other place. */
    public enum Shovel { BACK, HANDS, MOVING }

    /** The approved V2 clips. Ticks are the authored length; every loop runs until it is replaced. */
    public enum Clip {
        IDLE("idle", 160, true, Shovel.BACK),
        WALK("walk", 140, true, Shovel.BACK),
        WALK_TRUDGE("walk_trudge", 144, true, Shovel.BACK),
        DRAW("shovel_draw", 40, false, Shovel.MOVING),
        STOW("shovel_stow", 44, false, Shovel.MOVING),
        DIG("dig", 160, true, Shovel.HANDS),
        WALK_CARRY("walk_carry", 140, true, Shovel.HANDS),
        WALK_TRUDGE_CARRY("walk_trudge_carry", 144, true, Shovel.HANDS),
        PLACE("place", 26, false, Shovel.HANDS),
        GREET("greet", 46, false, Shovel.BACK),
        GREET_WORK("greet_work", 50, false, Shovel.HANDS),
        LEVELUP("levelup", 90, false, Shovel.HANDS),
        RECOVER("levelup_recover", 104, false, Shovel.HANDS),
        RUSTED_IDLE("rusted_idle", 200, true, Shovel.HANDS);

        public final String name;
        public final int ticks;
        public final boolean loop;
        public final Shovel shovel;

        Clip(String name, int ticks, boolean loop, Shovel shovel) {
            this.name = name; this.ticks = ticks; this.loop = loop; this.shovel = shovel;
        }

        static Clip named(String name) {
            for (Clip clip : values()) if (clip.name.equals(name)) return clip;
            throw new IllegalArgumentException("Unknown clip: " + name);
        }
    }

    /** How fast each clip plays compared with how it was authored. */
    public record Speeds(float work, float hustle, float trudge) {
        public static final Speeds AUTHORED = new Speeds(1, 1, 1);

        public Speeds {
            validateSpeed(work); validateSpeed(hustle); validateSpeed(trudge);
        }

        /** Walks follow his real ground speed; only the work clips follow the configured speed. */
        public float of(Clip clip) {
            return switch (clip) {
                case WALK, WALK_CARRY -> hustle;
                case WALK_TRUDGE, WALK_TRUDGE_CARRY -> trudge;
                case DRAW, STOW, DIG, PLACE -> work;
                default -> 1f;
            };
        }

        /** Rounded up to a server tick so a clip is never cut short. */
        public long ticks(Clip clip) {
            return Math.max(1L, (long) Math.ceil(clip.ticks / (double) of(clip) - 0.00001));
        }
    }

    private final Consumer<Clip> player;
    private final Speeds speeds;
    private final BooleanSupplier rendered;
    private Clip clip;
    private long until;
    private boolean drawn;
    private boolean arrived;
    /** One celebration covers every level gained this soon after it. */
    static final int LEVEL_QUIET_TICKS = 600;
    private enum Celebration { NONE, DUE, CHEER, RECOVER, STOW }
    private Celebration celebration = Celebration.NONE;
    private boolean levelPending;
    private boolean cutShort;
    private long quietUntil;
    private long lastTick;
    private int greetings;
    private boolean placementPending;
    private Clip previewNext;
    private long previewUntil;

    public GroundworkerAnimation(Consumer<Clip> player) { this(player, Speeds.AUTHORED, () -> true); }

    /** {@code rendered} says whether the running timed clip has really shown its last pose. */
    public GroundworkerAnimation(Consumer<Clip> player, Speeds speeds, BooleanSupplier rendered) {
        this.player = player;
        this.speeds = speeds;
        this.rendered = rendered;
    }

    public static float validateSpeed(double value) {
        float speed = (float) value;
        if (!Float.isFinite(speed) || speed <= 0) throw new IllegalArgumentException("Animation speed must be finite and positive");
        return speed;
    }

    public Clip clip() { return clip; }
    /** True from the moment the draw starts until the stow starts. */
    public boolean drawn() { return drawn; }
    /** Levels gained during a celebration, or shortly after one, are covered by it. */
    public void levelUp() {
        if (celebration == Celebration.NONE && lastTick >= quietUntil) levelPending = true;
    }
    /** A level is waiting to be celebrated; it starts once {@link #celebrate} says he stands still. */
    public boolean wantsCelebration() { return levelPending; }
    /** Draw if needed, levelup, recover, and stow if there is no work to go back to. */
    public void celebrate() { levelPending = false; celebration = Celebration.DUE; }
    public boolean celebrating() { return celebration != Celebration.NONE; }
    /** Drops the rest of the celebration. A draw or stow still finishes, so the shovel stays right. */
    public void stopCelebrating() {
        levelPending = false;
        if (celebration == Celebration.NONE) return;
        celebration = Celebration.NONE;
        cutShort = true;
        quietUntil = lastTick + LEVEL_QUIET_TICKS;
    }
    public void greet() { greetings++; }
    /** The job started working on something within reach. */
    public void working() { arrived = true; }
    /** Bursts collapse into one pending place; events during a place are dropped. */
    public void place() {
        arrived = true;
        if (clip != Clip.PLACE) placementPending = true;
    }
    public void replay() { if (clip != null) player.accept(clip); }

    /** Shows one clip, moving the shovel first when it is in the wrong place. */
    public void preview(Clip next) {
        if (next == Clip.LEVELUP) levelPending = !celebrating();
        else previewNext = next;
    }

    public void tick(long now, boolean session, Gait walk, boolean rusted) {
        lastTick = now;
        if (!session) arrived = false;
        // The job may move him on in the middle of a place; walking wins, or his feet would slide.
        boolean cut = clip == Clip.PLACE && (walk != Gait.NONE || celebrating())
                || celebrating() && (clip == Clip.GREET || clip == Clip.GREET_WORK)
                || cutShort && (clip == Clip.LEVELUP || clip == Clip.RECOVER);
        cutShort = false;
        if (clip != null && !clip.loop && !cut && !finished(now)) return;
        if (celebrating() && celebrate(session && arrived || rusted, now)) return;
        if (now < previewUntil) return;
        boolean walking = walk != Gait.NONE;

        if (previewNext != null) {
            boolean needsDrawn = previewNext == Clip.STOW || previewNext.shovel == Shovel.HANDS;
            if (needsDrawn != drawn) { set(needsDrawn ? Clip.DRAW : Clip.STOW, now); return; }
            Clip next = previewNext;
            previewNext = null;
            if (next.loop) previewUntil = now + speeds.ticks(next);
            set(next, now);
            return;
        }

        boolean atWork = session && arrived;
        if (!drawn && (atWork || rusted && !walking)) { set(Clip.DRAW, now); return; }
        if (drawn && !atWork && !rusted && !walking) {
            placementPending = false;
            set(Clip.STOW, now);
            return;
        }
        if (!drawn) placementPending = false;
        // Greetings wait for a walk to end: his feet would slide under them.
        if (greetings > 0 && !walking) {
            greetings--;
            set(drawn ? Clip.GREET_WORK : Clip.GREET, now);
            return;
        }
        if (placementPending && !walking) { set(Clip.PLACE, now); return; }
        set(baseline(session, walk, rusted), now);
    }

    /** The next clip of the celebration; false once it is over. */
    private boolean celebrate(boolean keepsShovel, long now) {
        switch (celebration) {
            case DUE -> {
                if (!drawn) { set(Clip.DRAW, now); return true; }
                celebration = Celebration.CHEER;
                set(Clip.LEVELUP, now);
                return true;
            }
            case CHEER -> {
                celebration = Celebration.RECOVER;
                set(Clip.RECOVER, now);
                return true;
            }
            case RECOVER -> {
                if (!keepsShovel) {
                    celebration = Celebration.STOW;
                    set(Clip.STOW, now);
                    return true;
                }
            }
            default -> { }
        }
        celebration = Celebration.NONE;
        quietUntil = now + LEVEL_QUIET_TICKS;
        return false;
    }

    private Clip baseline(boolean session, Gait walk, boolean rusted) {
        return switch (walk) {
            case HUSTLE -> drawn ? Clip.WALK_CARRY : Clip.WALK;
            case TRUDGE -> drawn ? Clip.WALK_TRUDGE_CARRY : Clip.WALK_TRUDGE;
            case NONE -> !drawn ? Clip.IDLE : rusted && !session ? Clip.RUSTED_IDLE : Clip.DIG;
        };
    }

    private boolean finished(long now) { return now >= until && rendered.getAsBoolean(); }

    private void set(Clip next, long now) {
        if (clip == next && next.loop) return;
        if (next == Clip.DRAW) drawn = true;
        if (next == Clip.STOW) drawn = false;
        if (next == Clip.PLACE) placementPending = false;
        clip = next;
        until = next.loop ? now : now + speeds.ticks(next);
        player.accept(next);
    }
}
