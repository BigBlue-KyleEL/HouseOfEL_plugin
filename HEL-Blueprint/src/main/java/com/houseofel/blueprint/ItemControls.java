package com.houseofel.blueprint;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

/**
 * HoloPrint-style item controls for Bedrock builders: swing (tap) or use (long-press) while holding
 * leather steps the layer (sneak = down), amethyst shard changes opacity (sneak = less), brick hides/shows.
 * HoloPrint's own item controls need a hit on the hologram entity, which our carrier doesn't have,
 * so the server does it instead through the same per-player view as /blueprint.
 *
 * Bedrock taps reach Paper as (checked against Geyser 2.12.1-b1276 + ViaVersion 5.12.2, Paper 26.1.2):
 * - air tap: Geyser sends a punch (26.3) on the MISSED_SWING input, ViaVersion turns it into a main-hand swing,
 *   Paper ray-traces the swing and fires LEFT_CLICK_AIR when it hits nothing;
 * - block tap/hold: Geyser's block-break handler sends START_DESTROY_BLOCK, Paper fires LEFT_CLICK_BLOCK;
 * - use in air / on a block: ServerboundUseItem / UseItemOn, Paper fires RIGHT_CLICK_AIR / RIGHT_CLICK_BLOCK.
 * Paper fires the *_AIR actions already cancelled, so the handler must not ignore cancelled events.
 */
final class ItemControls implements Listener {

    enum Action { LAYER_UP, LAYER_DOWN, OPACITY_UP, OPACITY_DOWN, TOGGLE }

    static final long DEBOUNCE_MILLIS = 250;

    /** The item-controls config section. */
    record Settings(boolean enabled, double radius, boolean cancelInteraction,
                    Material layerItem, Material opacityItem, Material toggleItem) {

        static final Settings DEFAULT = new Settings(true, 96, true, Material.LEATHER, Material.AMETHYST_SHARD, Material.BRICK);

        /** Missing keys take the default; a bad item name is warned about and takes the default too. */
        static Settings from(ConfigurationSection s, Consumer<String> warn) {
            if (s == null) {
                return DEFAULT;
            }
            return new Settings(
                    s.getBoolean("enabled", DEFAULT.enabled),
                    Math.max(0, s.getDouble("radius", DEFAULT.radius)),
                    s.getBoolean("cancel-interaction", DEFAULT.cancelInteraction),
                    item(s, "layer-item", DEFAULT.layerItem, warn),
                    item(s, "opacity-item", DEFAULT.opacityItem, warn),
                    item(s, "toggle-item", DEFAULT.toggleItem, warn));
        }

        private static Material item(ConfigurationSection s, String key, Material fallback, Consumer<String> warn) {
            String name = s.getString(key);
            if (name == null) {
                return fallback;
            }
            Material m = Material.matchMaterial(name);
            if (m == null || m == Material.AIR) {
                warn.accept("item-controls." + key + ": '" + name + "' is not an item; using " + fallback.name().toLowerCase(Locale.ROOT));
                return fallback;
            }
            return m;
        }

        /** The control for what the player holds, or null when it isn't a control item. */
        Action action(Material held, boolean sneaking) {
            if (held == null) {
                return null;
            }
            if (held == layerItem) {
                return sneaking ? Action.LAYER_DOWN : Action.LAYER_UP;
            }
            if (held == opacityItem) {
                return sneaking ? Action.OPACITY_DOWN : Action.OPACITY_UP;
            }
            if (held == toggleItem) {
                return Action.TOGGLE;
            }
            return null;
        }
    }

    /** At most one action per player per gap; holding the button must not run through the layers. */
    static final class Debounce {
        private final long gapMillis;
        private final Map<UUID, Long> last = new HashMap<>();

        Debounce(long gapMillis) {
            this.gapMillis = gapMillis;
        }

        boolean tryAcquire(UUID player, long nowMillis) {
            Long prev = last.get(player);
            if (prev != null && nowMillis - prev < gapMillis) {
                return false;
            }
            last.put(player, nowMillis);
            return true;
        }

        void forget(UUID player) {
            last.remove(player);
        }
    }

    /** True when (x, y, z) is within radius blocks of the tile's box (inside the tile counts as 0). */
    static boolean inRange(Tile tile, double x, double y, double z, double radius) {
        return distanceSq(tile, x, y, z) <= radius * radius;
    }

    /** Squared distance from (x, y, z) to the tile's box; 0 inside it. */
    static double distanceSq(Tile tile, double x, double y, double z) {
        double dx = outside(x, tile.ox(), tile.ox() + tile.sx());
        double dy = outside(y, tile.oy(), tile.oy() + tile.sy());
        double dz = outside(z, tile.oz(), tile.oz() + tile.sz());
        return dx * dx + dy * dy + dz * dz;
    }

    private static double outside(double v, double min, double max) {
        return v < min ? min - v : v > max ? v - max : 0;
    }

    static UnaryOperator<BlueprintView> op(Action action, int height) {
        return switch (action) {
            case LAYER_UP -> v -> v.layerUp(height);
            case LAYER_DOWN -> v -> v.layerDown(height);
            case OPACITY_UP -> BlueprintView::opacityUp;
            case OPACITY_DOWN -> BlueprintView::opacityDown;
            case TOGGLE -> BlueprintView::toggle;
        };
    }

    /** Action-bar text: "Layer 12/71 (Y 52) · single", "All layers", "Opacity 60%", "Hologram hidden". */
    static String feedback(Action action, BlueprintView v, int height, int originY) {
        String text = switch (action) {
            case LAYER_UP, LAYER_DOWN -> switch (v.mode()) {
                case ALL -> "All layers";
                case SINGLE -> "Layer " + v.clampLayer(height) + "/" + height + " (Y " + (originY + v.clampLayer(height)) + ") · single";
                case UP_TO -> "Layer " + v.clampLayer(height) + "/" + height + " (Y " + (originY + v.clampLayer(height)) + ") · up to";
            };
            case OPACITY_UP, OPACITY_DOWN -> "Opacity " + v.opacityPercent() + "%";
            case TOGGLE -> v.visible() ? "Hologram shown" : "Hologram hidden";
        };
        return action != Action.TOGGLE && !v.visible() ? text + " (hidden)" : text;
    }

    private final HELBlueprint plugin;
    private final Debounce debounce = new Debounce(DEBOUNCE_MILLIS);
    private Settings settings;

    ItemControls(HELBlueprint plugin, Settings settings) {
        this.plugin = plugin;
        this.settings = settings;
    }

    void settings(Settings settings) {
        this.settings = settings;
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onInteract(PlayerInteractEvent event) {
        if (!settings.enabled || event.getHand() == EquipmentSlot.OFF_HAND
                || event.getAction() == org.bukkit.event.block.Action.PHYSICAL) {
            return;
        }
        Player player = event.getPlayer();
        Action action = settings.action(player.getInventory().getItemInMainHand().getType(), player.isSneaking());
        if (action == null || !plugin.seesBlueprints(player) || !plugin.canView(player)) {
            return;
        }
        Block block = event.getClickedBlock();
        // Using a chest/door/button while holding leather near the blueprint should still open it.
        if (event.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK && block != null && usable(block)) {
            return;
        }
        // The tile they're inside, else the nearest active one in their world.
        Tile tile = plugin.targetTile(player);
        Location at = player.getLocation();
        if (tile == null || !inRange(tile, at.getX(), at.getY(), at.getZ(), settings.radius)) {
            return;
        }
        if (block != null && settings.cancelInteraction) {
            event.setCancelled(true);
        }
        if (!debounce.tryAcquire(player.getUniqueId(), System.currentTimeMillis())) {
            return;
        }
        int height = HELBlueprint.height(tile);
        BlueprintView next = plugin.changeView(player, tile, op(action, height), false);
        if (next != null) {
            player.sendActionBar(Component.text(tile.id() + ": " + feedback(action, next, height, HELBlueprint.originY(tile)), NamedTextColor.AQUA));
        }
    }

    /**
     * Paper deprecates isInteractable as approximate (it says yes to some blocks, like stairs, that do nothing),
     * with no replacement. Here an approximate yes only means that block keeps its normal right-click.
     */
    @SuppressWarnings("deprecation")
    private static boolean usable(Block block) {
        return block.getType().isInteractable();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        debounce.forget(event.getPlayer().getUniqueId());
    }
}
