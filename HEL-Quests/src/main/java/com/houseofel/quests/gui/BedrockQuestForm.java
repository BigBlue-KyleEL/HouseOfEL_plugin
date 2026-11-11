package com.houseofel.quests.gui;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.geysermc.cumulus.form.Form;
import org.geysermc.cumulus.form.ModalForm;
import org.geysermc.cumulus.form.SimpleForm;
import org.geysermc.floodgate.api.FloodgateApi;
import org.geysermc.floodgate.api.player.FloodgatePlayer;

import java.util.List;

/** Bedrock (Floodgate) players: native forms, same approach as HEL-Builder's BedrockJobForm. */
public final class BedrockQuestForm implements QuestScreens {

    private final Plugin plugin;

    public BedrockQuestForm(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public void showChoice(Player player, String title, List<String> lines, String acceptLabel, String declineLabel,
                           Runnable onAccept, Runnable onDecline) {
        send(player, ModalForm.builder()
                .title(title)
                .content(String.join("\n\n", lines))
                .button1(acceptLabel)
                .button2(declineLabel)
                .validResultHandler(response -> onMain(player,
                        response.clickedButtonId() == 0 ? onAccept : onDecline))
                .build());
    }

    @Override
    public void showLines(Player player, String title, List<String> lines) {
        send(player, SimpleForm.builder()
                .title(title)
                .content(String.join("\n\n", lines))
                .button("Okay")
                .build());
    }

    private void onMain(Player player, Runnable action) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) action.run();
        });
    }

    private static void send(Player player, Form form) {
        FloodgatePlayer fp = FloodgateApi.getInstance().getPlayer(player.getUniqueId());
        if (fp != null) fp.sendForm(form);
    }
}
