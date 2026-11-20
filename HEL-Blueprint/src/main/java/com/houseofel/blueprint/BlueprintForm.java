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
 * Tap-only hologram controls for Bedrock (phones/tablets): /blueprint opens this menu. Each button changes
 * the player's own view and reopens the menu, so stepping through layers is just repeated taps.
 * Kept in its own class (like {@link FloodgateCheck}) so Cumulus/Floodgate classes only load when Floodgate is there.
 */
final class BlueprintForm {

    private final HELBlueprint plugin;

    BlueprintForm(HELBlueprint plugin) {
        this.plugin = plugin;
    }

    void open(Player player) {
        FloodgatePlayer fp = FloodgateApi.getInstance().getPlayer(player.getUniqueId());
        if (fp == null) {
            return;
        }
        // Fixed for this menu: the blueprint they're in (else the nearest) when it opened.
        Tile tile = plugin.targetTile(player);
        BlueprintView view = plugin.viewOf(player, tile);
        int height = HELBlueprint.height(tile);

        String content = tile == null
                ? "No blueprint is shared in this world right now. Your settings are kept for the next one.\n\nShowing: "
                        + view.describe(height, HELBlueprint.originY(tile))
                : "Blueprint " + tile.id() + " (the one you're in, or the nearest)\nShowing: " + view.describe(height, HELBlueprint.originY(tile))
                        + "\n\nLayer 0 is the bottom of the tile (Y " + tile.oy() + ").";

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
        add(labels, actions, "Close", null);
        int pickIndex = 2;
        int closeIndex = labels.size() - 1;

        SimpleForm.Builder builder = SimpleForm.builder().title("Blueprint").content(content);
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
                open(player);
            });
        });
        fp.sendForm(builder.build());
    }

    private void openPicker(Player player, Tile tile) {
        FloodgatePlayer fp = FloodgateApi.getInstance().getPlayer(player.getUniqueId());
        if (fp == null) {
            return;
        }
        int height = HELBlueprint.height(tile);
        BlueprintView view = plugin.viewOf(player, tile);
        String label = tile == null ? "Layer (from the bottom)" : "Layer (0 = Y " + tile.oy() + ", " + (height - 1) + " = Y " + (tile.oy() + height - 1) + ")";
        CustomForm form = CustomForm.builder()
                .title("Pick a layer")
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
                        open(player);
                    });
                })
                .closedOrInvalidResultHandler(() -> Bukkit.getScheduler().runTask(plugin, () -> {
                    if (player.isOnline()) {
                        open(player);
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
