package com.houseofel.builder.npc.summon;

import com.houseofel.builder.death.DeathRecordStore;
import com.houseofel.builder.npc.BuilderNpcService;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.citizensnpcs.api.CitizensAPI;
import net.citizensnpcs.api.npc.NPC;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * "&lt;Name&gt;, prithee come hither." in chat calls that Helper over (Java and Bedrock alike —
 * Geyser shares chat). The chat line itself is never cancelled; everyone still sees it,
 * then the Helper answers the speaker alone. Chat arrives off the main thread, so only a
 * string check happens here — the NPC lookup, owner check and the summon itself run on
 * the main thread.
 */
public final class HelperSummonListener implements Listener {

    private final Plugin plugin;
    private final BuilderNpcService npcService;
    private final DeathRecordStore deathRecordStore;
    private final HelperSummonService summonService;
    private final SummonCooldown cooldown = new SummonCooldown();

    public HelperSummonListener(Plugin plugin, BuilderNpcService npcService, DeathRecordStore deathRecordStore,
                                HelperSummonService summonService) {
        this.plugin = plugin;
        this.npcService = npcService;
        this.deathRecordStore = deathRecordStore;
        this.summonService = summonService;
    }

    @EventHandler(ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        if (!summonService.enabled()) return;
        String phrase = summonService.phrase();
        String message = PlainTextComponentSerializer.plainText().serialize(event.message());
        if (!SummonPhrase.endsWithPhrase(message, phrase)) return;

        Player player = event.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> handle(player, message, phrase));
    }

    private void handle(Player player, String message, String phrase) {
        if (!player.isOnline()) return;
        UUID speaker = player.getUniqueId();
        List<SummonPhrase.Candidate<NPC>> candidates = new ArrayList<>();
        for (NPC npc : CitizensAPI.getNPCRegistry()) {
            if (!npcService.isHelper(npc)) continue;
            String name = BuilderNpcService.baseNameOf(npc);
            // Owner lookup is a database read — only for Helpers whose name actually matches.
            if (!SummonPhrase.matches(message, name, phrase)) continue;
            candidates.add(new SummonPhrase.Candidate<>(npc, name, deathRecordStore.ownerOf(npc.getUniqueId())));
        }
        NPC target = SummonPhrase.findTarget(message, phrase, speaker, candidates);
        if (target == null) return;
        if (!cooldown.tryUse(speaker, summonService.cooldownMillis())) return;
        summonService.summonAndReply(player, target);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        cooldown.forget(event.getPlayer().getUniqueId());
    }
}
