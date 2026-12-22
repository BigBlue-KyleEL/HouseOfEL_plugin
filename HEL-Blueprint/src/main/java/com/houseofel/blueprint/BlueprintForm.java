package com.houseofel.blueprint;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.geysermc.cumulus.form.CustomForm;
import org.geysermc.cumulus.form.SimpleForm;
import org.geysermc.floodgate.api.FloodgateApi;
import org.geysermc.floodgate.api.player.FloodgatePlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

/**
 * Tap-only hologram controls for Bedrock (phones/tablets), for one build at a time. Tapping a build's marker opens
 * it for that build; /blueprint opens it for the build they're in, else the nearest. Each button changes the
 * player's own view of that build and reopens the menu on the same build, so stepping through layers is just
 * repeated taps.
 * Kept in its own class (like {@link FloodgateCheck}) so Cumulus/Floodgate classes only load when Floodgate is there.
 */
final class BlueprintForm {

    private final HELBlueprint plugin;

    BlueprintForm(HELBlueprint plugin) {
        this.plugin = plugin;
    }

    /** /blueprint: the build they're in, else the nearest. */
    void open(Player player) {
        open(player, plugin.targetTile(player));
    }

    /** The menu for this build (null: none active in their world). */
    void open(Player player, Tile tile) {
        FloodgatePlayer fp = FloodgateApi.getInstance().getPlayer(player.getUniqueId());
        if (fp == null) {
            return;
        }
        BlueprintView view = plugin.viewOf(player, tile);
        int height = HELBlueprint.height(tile);
        String content = content(tile, view.describe(height, HELBlueprint.originY(tile)), plugin.visibleBuilds(player).size() > 1);

        List<String> labels = new ArrayList<>();
        List<UnaryOperator<BlueprintView>> actions = new ArrayList<>();
        add(labels, actions, "Layer up", v -> v.layerUp(height));
        add(labels, actions, "Layer down", v -> v.layerDown(height));
        add(labels, actions, "Pick a layer...", null);
        add(labels, actions, "Show all layers", BlueprintView::showAll);
        if (view.mode() == BlueprintView.Mode.UP_TO) {
            add(labels, actions, "Show only one layer", v -> v.mode(BlueprintView.Mode.SINGLE));
        } else {
            add(labels, actions, "Show layers below too", v -> v.mode(BlueprintView.Mode.UP_TO));
        }
        add(labels, actions, "More solid", BlueprintView::opacityUp);
        add(labels, actions, "More see-through", BlueprintView::opacityDown);
        add(labels, actions, view.visible() ? "Hide hologram" : "Show hologram", BlueprintView::toggle);
        add(labels, actions, wrongBlocksLabel(view), BlueprintView::toggleWrongBlocks);
        add(labels, actions, "Close", null);
        int pickIndex = 2;
        int closeIndex = labels.size() - 1;

        SimpleForm.Builder builder = SimpleForm.builder().title(title(tile)).content(content);
        labels.forEach(builder::button);
        builder.validResultHandler(response -> {
            int id = response.clickedButtonId();
            if (id == closeIndex) {
                return;
            }
            // Form responses arrive off the main thread.
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!player.isOnline()) {
                    return;
                }
                if (id == pickIndex) {
                    openPicker(player, tile);
                    return;
                }
                plugin.changeView(player, tile, actions.get(id), false);
                reopen(player, tile);
            });
        });
        fp.sendForm(builder.build());
    }

    /** After a button: the same build again (as it is now), or the default pick if it has ended meanwhile. */
    private void reopen(Player player, Tile tile) {
        Tile now = tile == null ? null : plugin.activeTile(tile.id());
        if (tile != null && now == null) {
            open(player);
        } else {
            open(player, now);
        }
    }

    /** Red / orange outlines on blocks already in the way ({@link WrongBlocks}). */
    static String wrongBlocksLabel(BlueprintView view) {
        return view.wrongBlocks() ? "Hide wrong blocks" : "Show wrong blocks";
    }

    static String title(Tile tile) {
        return tile == null ? "Blueprint" : tile.id();
    }

    /** The menu text; the first line names the build. */
    static String content(Tile tile, String showing, boolean severalActive) {
        if (tile == null) {
            return "No blueprint is shared in this world right now. Your settings are kept for the next one.\n\nShowing: " + showing;
        }
        return tile.id() + "\nShowing: " + showing
                + "\n\nLayer 0 is the bottom of the build (Y " + tile.oy() + ")."
                + "\nRed outline: a block that should be something else. Orange: a block that shouldn't be there."
                + (severalActive ? "\nTap another build's name tag to change that one instead." : "");
    }

    void openPicker(Player player, Tile tile) {
        FloodgatePlayer fp = FloodgateApi.getInstance().getPlayer(player.getUniqueId());
        if (fp == null) {
            return;
        }
        int height = HELBlueprint.height(tile);
        BlueprintView view = plugin.viewOf(player, tile);
        String label = tile == null ? "Layer (from the bottom)" : "Layer (0 = Y " + tile.oy() + ", " + (height - 1) + " = Y " + (tile.oy() + height - 1) + ")";
        CustomForm form = CustomForm.builder()
                .title(tile == null ? "Pick a layer" : "Pick a layer: " + tile.id())
                .slider(label, 0, height - 1, 1, view.clampLayer(height))
                .toggle("Show the layers below it too", view.mode() == BlueprintView.Mode.UP_TO)
                .validResultHandler(response -> {
                    int layer = Math.round(response.asSlider(0));
                    boolean upTo = response.asToggle(1);
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        if (!player.isOnline()) {
                            return;
                        }
                        plugin.changeView(player, tile, v -> v.setLayer(layer, height)
                                .mode(upTo ? BlueprintView.Mode.UP_TO : BlueprintView.Mode.SINGLE), false);
                        reopen(player, tile);
                    });
                })
                .closedOrInvalidResultHandler(() -> Bukkit.getScheduler().runTask(plugin, () -> {
                    if (player.isOnline()) {
                        reopen(player, tile);
                    }
                }))
                .build();
        fp.sendForm(form);
    }

    private static void add(List<String> labels, List<UnaryOperator<BlueprintView>> actions, String label,
                            UnaryOperator<BlueprintView> action) {
        labels.add(label);
        actions.add(action);
    }
}
