package com.houseofel.weapons.fx;

import com.houseofel.weapons.engine.ScytheFrames;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** {@link ScytheFxJava}: one item display per effect, flipping through the pack's models ({@link ScytheFrames}). */
public final class ScytheDisplays implements ScytheFxJava {
    private final Plugin plugin;
    private final ScytheFrames frames;
    private final Map<String, ItemStack> stacks = new HashMap<>();
    private final Set<String> missing = new HashSet<>();

    public ScytheDisplays(Plugin plugin, ScytheFrames frames) {
        this.plugin = plugin;
        this.frames = frames;
    }

    /** Frame {@code n} of the item {@code hel_weapons:fx/v2/<sheet>}, on {@code base} (its other data stays). */
    public static ItemStack picture(ItemStack base, String sheet, int n) {
        ItemStack s = base.clone();
        ItemMeta meta = s.getItemMeta();
        meta.setItemModel(new NamespacedKey("hel_weapons", "fx/v2/" + sheet));
        var data = meta.getCustomModelDataComponent();
        data.setFloats(List.of((float) n));
        meta.setCustomModelDataComponent(data);
        s.setItemMeta(meta);
        return s;
    }

    private ItemStack stack(String sheet, int n) {
        return n < 0 ? new ItemStack(Material.AIR) : stacks.computeIfAbsent(sheet + "#" + n, k -> picture(new ItemStack(Material.PAPER), sheet, n));
    }

    @Override
    public Shown draw(String name, Location at, double scale, int variant, int age) {
        ScytheFrames.Sheet sheet = frames.of(name);
        if (sheet == null) {
            if (missing.add(name)) plugin.getLogger().warning("[scythe fx] no Java models for " + name);
            return null;
        }
        return new One(name, ScytheFrames.sheet(name), sheet.scale() * scale, scale, at, variant, age);
    }

    private static final int LATE = 2;

    private final class One implements Shown {
        private final String name, sheet;
        private final double size, scale;
        private final ItemDisplay d;
        private final Set<UUID> shown = new HashSet<>();
        private int wants, variant, age, changed, frame = Integer.MIN_VALUE;
        private boolean joined;
        /** What holds a mob waits as long as the game takes to show the mob where it is (mobs glide there, displays don't). */
        private final ArrayDeque<Location> places = new ArrayDeque<>();
        private final ArrayDeque<Integer> numbers = new ArrayDeque<>();
        private final boolean late;
        private Location goal;
        private double stretch = Double.NaN, along, pitch;

        One(String name, String sheet, double size, double scale, Location at, int variant, int age) {
            this.name = name;
            this.sheet = sheet;
            this.size = size;
            this.scale = scale;
            this.variant = variant;
            this.age = age;
            this.late = name.startsWith("hook_in") || name.startsWith("hook_wrap") || name.startsWith("hook_side");
            this.goal = at.clone();
            this.wants = variant;
            this.d = at.getWorld().spawn(at, ItemDisplay.class, e -> {
                e.setPersistent(false);
                e.setVisibleByDefault(false);
                e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
                e.setShadowRadius(0);
                e.setViewRange(2);
                e.setTeleportDuration(1);
                e.setBillboard(name.equals("sun_o") ? Display.Billboard.VERTICAL : name.equals("sun_h") || LeekFx.sign(name) ? Display.Billboard.CENTER : Display.Billboard.FIXED);
                e.addScoreboardTag(ScytheFx.TAG);
                e.addScoreboardTag(ScytheFx.OWN);
            });
            update();
        }

        /** ducky's aura rings: a tilted model that the client turns by itself, a new goal every ten ticks. */
        private boolean ring() {
            if (!name.startsWith("leek_ring")) return false;
            boolean first = name.endsWith("0");
            if (frame == 0 && age % 10 != 0) return true;
            if (frame != 0) d.setItemStack(stack(sheet, frame = 0));
            Quaternionf tilt = first ? new Quaternionf().rotateX((float) Math.toRadians(6))
                    : new Quaternionf().rotateZ((float) Math.toRadians(-8)).rotateX((float) Math.toRadians(-8));
            float turned = (float) Math.toRadians((first ? 5 : -7) * (double) ((age / 10 + (age == 0 ? 0 : 1)) * 10 % 360));
            d.setInterpolationDelay(0);
            d.setInterpolationDuration(age == 0 ? 0 : 10);
            d.setTransformation(new Transformation(new Vector3f(), tilt.rotateY(turned), new Vector3f((float) size, (float) size, (float) size), new Quaternionf()));
            return true;
        }

        private void update() {
            if (ring()) return;
            ScytheFrames.Look l = frames.look(name, variant, age, age - changed, joined);
            if (l.frame() != frame) d.setItemStack(stack(sheet, frame = l.frame()));
            boolean aims = !name.startsWith("line_");           // a dash line's number is only a length
            double p = aims ? variant == 0 ? 0 : ScytheFrames.pitch(variant) : 0;
            if (name.startsWith("rift_n") || name.startsWith("rift_e")) p = 0;
            if (l.stretch() == stretch && l.along() == along && p == pitch) return;
            boolean first = Double.isNaN(stretch);
            stretch = l.stretch();
            along = l.along();
            pitch = p;
            double a = Math.toRadians(p), way = along * scale / 16;
            d.setInterpolationDelay(0);
            d.setInterpolationDuration(first || age == 2 && name.equals("leek_note") ? 0 : 1);   // a note's first two models stand where it is
            d.setTransformation(new Transformation(new Vector3f(0, (float) (-Math.sin(a) * way), (float) (Math.cos(a) * way)),
                    LeekFx.sign(name) ? new Quaternionf().rotationY((float) Math.PI) : new Quaternionf().rotationX((float) a),   // one that turns with the camera has its back to it
                    new Vector3f((float) size, (float) size, (float) (size * stretch)), new Quaternionf()));
        }

        @Override
        public void viewers(List<Player> now) {
            for (Player v : now) if (shown.add(v.getUniqueId())) v.showEntity(plugin, d);
        }

        @Override
        public void move(Location at) {
            if (late) goal = at.clone();
            else d.teleport(at);
        }

        @Override
        public void variant(int value) {
            if (late && ScytheFrames.phase(value) == ScytheFrames.phase(variant)) wants = value;
            else apply(wants = value);
        }

        private void apply(int value) {
            if (ScytheFrames.phase(value) != ScytheFrames.phase(variant)) {
                joined |= ScytheFrames.phase(variant) > 0;
                changed = age;
            }
            variant = value;
            update();
        }

        @Override
        public void tick(int age) {
            this.age = age;
            if (late) {
                places.add(goal);
                numbers.add(wants);
                if (places.size() > LATE) {
                    d.teleport(places.poll());
                    int n = numbers.poll();
                    if (ScytheFrames.phase(n) == ScytheFrames.phase(variant)) variant = n;
                }
            }
            update();
        }

        @Override
        public void end() {
            d.remove();
        }

        @Override
        public int entities() {
            return 1;
        }
    }
}
