package com.houseofel.quests;

import com.houseofel.core.gui.GuiCapabilityService;
import com.houseofel.core.gui.UiPath;
import com.houseofel.quests.engine.PlayerItemBag;
import com.houseofel.quests.engine.QuestEngine;
import com.houseofel.quests.engine.TalkOutcome;
import com.houseofel.quests.gui.QuestScreens;
import com.houseofel.quests.model.QuestDefinition;
import com.houseofel.quests.model.QuestStep;
import com.houseofel.quests.model.RewardItem;
import net.citizensnpcs.api.event.NPCRightClickEvent;
import net.citizensnpcs.api.npc.NPC;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.stream.Collectors;

/** Right-click on a bound quest-giver NPC → the right screen for that player's quest state. */
final class QuestNpcListener implements Listener {

    private final HELQuests plugin;
    private final QuestEngine engine;
    private final Supplier<GuiCapabilityService> capability;
    private final QuestScreens java;
    private final QuestScreens bedrock;

    QuestNpcListener(HELQuests plugin, QuestEngine engine, Supplier<GuiCapabilityService> capability,
                     QuestScreens java, QuestScreens bedrock) {
        this.plugin = plugin;
        this.engine = engine;
        this.capability = capability;
        this.java = java;
        this.bedrock = bedrock;
    }

    @EventHandler
    public void onRightClick(NPCRightClickEvent event) {
        NPC npc = event.getNPC();
        List<QuestDefinition> quests = plugin.book().questsOf(npc.getId());
        if (quests.isEmpty()) return;
        event.setCancelled(true);
        Player player = event.getClicker();
        String title = ChatColor.stripColor(npc.getName());
        QuestScreens screens = screensFor(player);
        try {
            QuestDefinition quest = engine.pick(player.getUniqueId(), quests);
            TalkOutcome outcome = engine.talk(player.getUniqueId(), quest, new PlayerItemBag(player));
            plugin.getLogger().info(player.getName() + " -> " + title + " [" + quest.id() + ": "
                    + outcome.getClass().getSimpleName() + "]");
            switch (outcome) {
                case TalkOutcome.Offer o -> screens.showChoice(player, title, o.quest().dialogue(),
                        o.quest().acceptLabel(), o.quest().declineLabel(),
                        () -> onAccept(player, title, o.quest().id()),
                        () -> screensFor(player).showLines(player, title, List.of(o.quest().onDecline())));
                case TalkOutcome.Pending p -> screens.showLines(player, title, pendingLines(p));
                case TalkOutcome.Advanced a -> screens.showLines(player, title,
                        List.of("Thank you!", a.next().prompt()));
                case TalkOutcome.Completed c -> screens.showLines(player, title, completedLines(c.quest()));
                case TalkOutcome.AlreadyDone d -> screens.showLines(player, title, List.of(d.quest().alreadyDone()));
            }
        } catch (IOException e) {
            failed(player, e);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        plugin.store().evict(event.getPlayer().getUniqueId());
    }

    private void onAccept(Player player, String title, String questId) {
        // Look the quest up again: a /hel quest reload may have happened while the screen was open.
        QuestDefinition quest = plugin.book().quest(questId);
        if (quest == null) return;
        try {
            if (engine.accept(player.getUniqueId(), quest)) {
                screensFor(player).showLines(player, title, List.of(quest.onAccept()));
            }
        } catch (IOException e) {
            failed(player, e);
        }
    }

    private QuestScreens screensFor(Player player) {
        GuiCapabilityService cap = capability.get();
        return cap != null && cap.getUiPath(player) == UiPath.BEDROCK ? bedrock : java;
    }

    private void failed(Player player, IOException e) {
        plugin.getLogger().log(Level.SEVERE, "Quest state for " + player.getName() + " ("
                + player.getUniqueId() + ") could not be read or saved", e);
        player.sendMessage(Component.text(
                "Your quest records couldn't be loaded, so quests are paused for you. Please tell an admin.",
                NamedTextColor.RED));
    }

    private static List<String> pendingLines(TalkOutcome.Pending p) {
        List<String> lines = new ArrayList<>();
        lines.add(p.step().prompt());
        if (p.step() instanceof QuestStep.Deliver d) {
            lines.add("(" + p.have() + "/" + d.amount() + " " + itemName(d.item()) + ")");
        }
        return lines;
    }

    private static List<String> completedLines(QuestDefinition quest) {
        List<String> lines = new ArrayList<>(quest.completion());
        if (!quest.rewards().isEmpty()) {
            lines.add("Reward: " + quest.rewards().stream()
                    .map(QuestNpcListener::rewardLabel).collect(Collectors.joining(", ")));
        }
        return lines;
    }

    static String rewardLabel(RewardItem r) {
        return r.amount() + " " + itemName(r.item());
    }

    static String itemName(Material m) {
        return Arrays.stream(m.name().toLowerCase(Locale.ROOT).split("_"))
                .map(w -> Character.toUpperCase(w.charAt(0)) + w.substring(1))
                .collect(Collectors.joining(" "));
    }
}
