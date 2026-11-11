package com.houseofel.quests.gui;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.List;

/** Java players: native Paper Dialogs, same approach as HEL-Builder's JavaJobDialog. */
public final class JavaQuestDialog implements QuestScreens {

    private final Plugin plugin;

    public JavaQuestDialog(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public void showChoice(Player player, String title, List<String> lines, String acceptLabel, String declineLabel,
                           Runnable onAccept, Runnable onDecline) {
        ActionButton yes = ActionButton.create(Component.text(acceptLabel, NamedTextColor.YELLOW), null, 150,
                click(onAccept));
        ActionButton no = ActionButton.create(Component.text(declineLabel), null, 150, click(onDecline));
        player.showDialog(Dialog.create(factory -> factory.empty()
                .base(base(title, lines))
                .type(DialogType.confirmation(yes, no))));
    }

    @Override
    public void showLines(Player player, String title, List<String> lines) {
        player.showDialog(Dialog.create(factory -> factory.empty()
                .base(base(title, lines))
                .type(DialogType.notice(ActionButton.create(Component.text("Okay"), null, 100, null)))));
    }

    private static DialogBase base(String title, List<String> lines) {
        return DialogBase.builder(Component.text(title))
                .body(lines.stream().<DialogBody>map(l -> DialogBody.plainMessage(Component.text(l))).toList())
                .build();
    }

    private DialogAction click(Runnable action) {
        return DialogAction.customClick((view, audience) -> {
            if (audience instanceof Player p) {
                // Same as HEL-Builder: hop to the main thread before touching game state.
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (p.isOnline()) action.run();
                });
            }
        }, ClickCallback.Options.builder().build());
    }
}
