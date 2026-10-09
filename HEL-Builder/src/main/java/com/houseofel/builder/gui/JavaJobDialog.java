package com.houseofel.builder.gui;

import com.houseofel.builder.choice.GroundworkerL16Choice;
import com.houseofel.builder.choice.GroundworkerL8Choice;
import com.houseofel.builder.choice.MilestoneChoiceRecord;
import com.houseofel.builder.choice.MilestoneChoiceStore;
import com.houseofel.builder.death.DeathRecordStore;
import com.houseofel.builder.job.LandscapeBiome;
import com.houseofel.builder.job.LandscapeMode;
import com.houseofel.builder.npc.BuilderNpcService;
import com.houseofel.builder.npc.HelperLevelService;
import com.houseofel.builder.npc.Specialization;
import com.houseofel.builder.pathfinder.PathLighting;
import com.houseofel.builder.pathfinder.PathStyle;
import com.houseofel.builder.pathfinder.PathWidths;
import com.houseofel.builder.pathfinder.PathfinderAccess;
import com.houseofel.builder.region.RegionSelectionService;
import com.houseofel.builder.title.FlavorLadder;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.citizensnpcs.api.npc.NPC;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;

/**
 * Java's equivalent of {@link BedrockJobForm} — native Dialogs (Minecraft's own
 * server-driven menu system) instead of the old chest-style inventory. Task type and
 * target are each their own screen of direct-pick buttons rather than a single-option
 * "dropdown" input, which in vanilla is actually a cycle-through button, not a real
 * list — awkward once there are more than a couple of options, since missing the one
 * you want means cycling all the way back around. A short wizard (pick task type, pick
 * target, then toggles + confirm) stays a direct pick at every step regardless of how
 * many options exist.
 */
public final class JavaJobDialog {

    private final Plugin plugin;
    private final RegionSelectionService regionService;
    private final DeathRecordStore deathRecordStore;
    private final MilestoneChoiceStore choiceStore;
    private final HelperLevelService levelService;

    public JavaJobDialog(Plugin plugin, RegionSelectionService regionService, DeathRecordStore deathRecordStore,
                          MilestoneChoiceStore choiceStore, HelperLevelService levelService) {
        this.plugin = plugin;
        this.regionService = regionService;
        this.deathRecordStore = deathRecordStore;
        this.choiceStore = choiceStore;
        this.levelService = levelService;
    }

    public void open(Player player, NPC npc, Specialization specialization, int level) {
        showTaskTypeStep(player, npc, specialization, level);
    }

    /** Shown instead of the usual flow when the concurrency ceiling is full. */
    public void showBusy(Player player, NPC npc, String eta) {
        player.showDialog(Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(Component.text(BuilderNpcService.baseNameOf(npc) + " is busy"))
                        .body(List.of(DialogBody.plainMessage(Component.text(
                                "Can't help you right now, kiddo — every pair of hands is spoken "
                                        + "for. Check back in " + eta + "."))))
                        .build())
                .type(DialogType.notice(ActionButton.create(Component.text("Okay"), null, 100, null)))));
    }

    private void showTaskTypeStep(Player player, NPC npc, Specialization specialization, int level) {
        String name = BuilderNpcService.baseNameOf(npc);
        List<ActionButton> buttons = new ArrayList<>();
        // The four GENERAL jobs every Helper can be asked for. Deliberately not
        // TaskType.values() any more (Kyle, 2026-08-25): that included QUARRY, so every
        // Helper — Farmers included — was being offered Quarrying regardless of
        // specialization, level, or whether it had ever made a level-8 choice. The
        // specialised jobs are appended below, gated on the real pick.
        for (TaskType type : List.of(TaskType.MINE, TaskType.LUMBERJACK, TaskType.FARM, TaskType.CLEAR)) {
            // The task type matching this Helper's specialization gets a yellow tint;
            // the rest stay plain white.
            boolean isSpecialty = specialization != null && type == specialization.taskType();
            Component label = JobAvailability.comingSoon(type)
                    ? Component.text(JobAvailability.label(type), NamedTextColor.GRAY) : isSpecialty
                    ? Component.text(type.label(), NamedTextColor.YELLOW)
                    : Component.text(type.label());
            Component tooltip = JobAvailability.comingSoon(type) ? Component.text("Coming soon") : specialization == null ? null : Component.text(isSpecialty
                    ? name + "'s specialty — bonus drops apply here."
                    : "Not " + name + "'s specialty — no bonus drops.");
            buttons.add(ActionButton.create(label, tooltip, 150,
                    DialogAction.customClick(
                            (view, audience) -> {
                                if (audience instanceof Player p) {
                                    // showDialog sends a packet — stays on the main thread,
                                    // same as every other Bukkit call triggered from a click.
                                    Bukkit.getScheduler().runTask(plugin, () -> {
                                        if (JobAvailability.comingSoon(type)) {
                                            p.sendMessage(JobAvailability.refusal());
                                            showTaskTypeStep(p, npc, levelService.specializationOf(npc), levelService.levelOf(npc));
                                            return;
                                        }
                                        if (type == TaskType.QUARRY) {
                                            // Quarryman has no material choice — it digs
                                            // everything within its own footprint, so there's
                                            // nothing for a Target step to offer. Goes to the
                                            // depth picker instead of straight to confirm.
                                            showDepthStep(p, npc, Target.ANY_EARTH, TaskType.QUARRY);
                                        } else {
                                            showTargetStep(p, npc, type, specialization, level);
                                        }
                                    });
                                }
                            },
                            ClickCallback.Options.builder().build())));
        }

        TaskType specialised = specialisedJobFor(npc, specialization, level);
        if (specialised != null) {
            buttons.add(ActionButton.create(
                    Component.text("Lvl.8: " + specialised.label(), NamedTextColor.GOLD),
                    Component.text(specialised == TaskType.QUARRY
                            ? "Digs to any depth as a walkable staircase."
                            : "Fills and shapes terrain across the marked area."), 150,
                    DialogAction.customClick(
                            (view, audience) -> {
                                if (audience instanceof Player p) {
                                    Bukkit.getScheduler().runTask(plugin, () -> {
                                        if (specialised == TaskType.QUARRY) {
                                            showDepthStep(p, npc, Target.ANY_EARTH, TaskType.QUARRY);
                                        } else {
                                            showLandscapeConfirmStep(p, npc);
                                        }
                                    });
                                }
                            },
                            ClickCallback.Options.builder().build())));
        }

        if (hasCofferdam(npc, specialization, level)) {
            buttons.add(ActionButton.create(
                    Component.text("Lvl.16: Cofferdam", NamedTextColor.GOLD),
                    Component.text("Seals off an underwater area with dam walls and drains it."), 150,
                    DialogAction.customClick(
                            (view, audience) -> {
                                if (audience instanceof Player p) {
                                    Bukkit.getScheduler().runTask(plugin, () ->
                                            regionService.beginCofferdamJob(p, npc));
                                }
                            },
                            ClickCallback.Options.builder().build())));
        }

        if (hasShaftMiner(npc, specialization, level)) {
            buttons.add(ActionButton.create(
                    Component.text("Lvl.16: Shaft Miner", NamedTextColor.GOLD),
                    Component.text("Digs straight down, layer by layer, through the marked footprint."), 150,
                    DialogAction.customClick(
                            (view, audience) -> {
                                if (audience instanceof Player p) {
                                    Bukkit.getScheduler().runTask(plugin, () ->
                                            showDepthStep(p, npc, Target.ANY_EARTH, TaskType.SHAFT_MINER));
                                }
                            },
                            ClickCallback.Options.builder().build())));
        }

        if (PathfinderAccess.isUnlocked(choiceStore, npc, specialization, level)) {
            buttons.add(ActionButton.create(
                    Component.text("Lvl.16: " + TaskType.PATHFIND.label(), NamedTextColor.GOLD),
                    Component.text("Plans a road between points you mark and shows you the route first."), 150,
                    DialogAction.customClick(
                            (view, audience) -> {
                                if (audience instanceof Player p) {
                                    Bukkit.getScheduler().runTask(plugin, () -> showPathStyleStep(p, npc));
                                }
                            },
                            ClickCallback.Options.builder().build())));
        }

        // Name in the header, status block beneath it. The wide pad between the two is
        // vanilla dialog spacing and isn't adjustable from here — both alternatives were
        // tried in-game and were worse: a newline in the TITLE renders as an unprintable
        // box glyph mid-line (a header is strictly one line), and moving every line into
        // the body sits them together but leaves the title bar visibly empty. The gap is
        // the least-bad of the three.
        DialogBase.Builder base = DialogBase.builder(Component.text(entryTitle(npc, specialization)));
        List<DialogBody> body = statusBody(npc, specialization, level);
        if (!body.isEmpty()) {
            base.body(body);
        }

        player.showDialog(Dialog.create(factory -> factory.empty()
                .base(base.build())
                .type(DialogType.multiAction(buttons).build())));
    }

    /**
     * Shown instead of the usual task-type picker when this Helper is already mid-job —
     * same status content (flavour/hearts/XP bar/Rust), but a single "Okay" button rather
     * than dispatch options, since there's nothing to dispatch right now. Kyle's report,
     * 2026-08-20: right-clicking a busy Helper was still opening the full job menu.
     */
    public void showStatusOnly(Player player, NPC npc, Specialization specialization, int level) {
        DialogBase.Builder base = DialogBase.builder(Component.text(entryTitle(npc, specialization)));
        List<DialogBody> body = statusBody(npc, specialization, level);
        if (!body.isEmpty()) {
            base.body(body);
        }

        player.showDialog(Dialog.create(factory -> factory.empty()
                .base(base.build())
                .type(DialogType.notice(ActionButton.create(Component.text("Okay"), null, 100, null)))));
    }

    /**
     * Flavour line, hearts, XP bar, Rust line — in that order, each absent entirely when
     * not applicable (unassigned Helper, full health, not rusted) rather than shown empty.
     * Shared by both the normal dispatch menu and {@link #showStatusOnly} so the two can
     * never drift apart.
     */
    private List<DialogBody> statusBody(NPC npc, Specialization specialization, int level) {
        String flavor = FlavorLadder.flavorFor(specialization, level);
        String hearts = HelperTitleFormatter.heartsFor(npc);
        String xpBar = HelperTitleFormatter.xpBarFor(npc, specialization, levelService);
        String rustLine = HelperTitleFormatter.rustLineFor(npc, deathRecordStore);

        List<DialogBody> body = new ArrayList<>();
        if (flavor != null) {
            body.add(DialogBody.plainMessage(Component.text(flavor).decorate(TextDecoration.ITALIC)));
        }
        if (hearts != null) {
            body.add(DialogBody.plainMessage(Component.text(hearts, NamedTextColor.RED)));
        }
        if (xpBar != null) {
            body.add(DialogBody.plainMessage(Component.text(xpBar, NamedTextColor.GREEN)));
        }
        if (rustLine != null) {
            body.add(DialogBody.plainMessage(Component.text(rustLine, NamedTextColor.GOLD)));
        }
        return body;
    }

    /**
     * "<Name> — <Specialization> [WARY] [QUARRYMAN]", or just "<Name>" for a pre-1-F NPC
     * with no assignment. Bracket tags (scar choice, Choice-slot picks) are built by the
     * shared {@link HelperTitleFormatter} — see it for why this isn't inlined here.
     */
    private String entryTitle(NPC npc, Specialization specialization) {
        return HelperTitleFormatter.dispatchTitleOf(npc, specialization, deathRecordStore, choiceStore);
    }

    private void showClearingTargets(Player player, NPC npc) {
        List<ActionButton> buttons = new ArrayList<>();
        buttons.add(clearingButton(player, "Specific Block", () -> showClearingPicker(player, npc, "")));
        ClearingPicker.EverythingState state = ClearingPicker.everythingState(
                levelService.specializationOf(npc), levelService.levelOf(npc));
        if (state != ClearingPicker.EverythingState.HIDDEN) {
            buttons.add(clearingButton(player, state == ClearingPicker.EverythingState.AVAILABLE
                    ? "Everything" : "Everything (Unlocks at L3)", () -> {
                if (validateClearingPick(player, npc, Target.ANY_EARTH)) {
                    showConfirmStep(player, npc, TaskType.CLEAR, Target.ANY_EARTH, null, null);
                }
            }));
        }
        player.showDialog(Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(Component.text(BuilderNpcService.baseNameOf(npc) + " — Clearing")).build())
                .type(DialogType.multiAction(buttons).columns(1)
                        .exitAction(ActionButton.create(Component.text("Cancel"), null, 150, null)).build())));
    }

    /** The native multi-action dialog scrolls, so all matching buttons can be sent. */
    private void showClearingPicker(Player player, NPC npc, String query) {
        String search = ClearingPicker.query(query);
        List<Material> results = ClearingPicker.search(search);
        List<ActionButton> buttons = new ArrayList<>();
        buttons.add(ActionButton.create(Component.text("Search"), null, 250,
                DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player p && p.getUniqueId().equals(player.getUniqueId())) {
                        String submitted = view.getText("search");
                        Bukkit.getScheduler().runTask(plugin, () -> {
                            if (p.isOnline()) showClearingPicker(p, npc, submitted);
                        });
                    }
                }, ClickCallback.Options.builder().build())));
        for (Material material : results) {
            buttons.add(clearingButton(player, Target.blockLabel(material), () -> {
                try {
                    Target target = Target.specificBlock(material);
                    if (validateClearingPick(player, npc, target)) {
                        showConfirmStep(player, npc, TaskType.CLEAR, target, null, null);
                    }
                } catch (IllegalArgumentException invalid) {
                    player.sendMessage(Component.text("That block is no longer available for Clearing.", NamedTextColor.RED));
                    showClearingPicker(player, npc, search);
                }
            }));
        }
        String status = results.isEmpty() ? "No matching blocks. Try another name."
                : (search.isBlank() ? "Common picks" : results.size() + " matching blocks") + " — choose one block.";
        player.showDialog(Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(Component.text(BuilderNpcService.baseNameOf(npc) + " — Specific Block"))
                        .body(List.of(DialogBody.plainMessage(Component.text(status))))
                        .inputs(List.of(DialogInput.text("search", Component.text("Block name"))
                                .initial(search).maxLength(128).width(250).build())).build())
                .type(DialogType.multiAction(buttons).columns(1)
                        .exitAction(clearingButton(player, "Back", () -> showClearingTargets(player, npc))).build())));
    }

    private ActionButton clearingButton(Player player, String label, Runnable action) {
        return ActionButton.create(Component.text(label), null, 250,
                DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player p && p.getUniqueId().equals(player.getUniqueId())) {
                        Bukkit.getScheduler().runTask(plugin, () -> { if (p.isOnline()) action.run(); });
                    }
                }, ClickCallback.Options.builder().build()));
    }

    private boolean validateClearingPick(Player player, NPC npc, Target target) {
        if (ClearingPicker.isAllowed(target, levelService.specializationOf(npc), levelService.levelOf(npc))) return true;
        player.sendMessage(Component.text(target == Target.ANY_EARTH
                ? "Everything unlocks at Groundworker L3." : "That Clearing target is no longer available.", NamedTextColor.YELLOW));
        showClearingTargets(player, npc);
        return false;
    }

    private void showTargetStep(Player player, NPC npc, TaskType taskType, Specialization specialization, int level) {
        if (taskType == TaskType.CLEAR) {
            showClearingTargets(player, npc);
            return;
        }
        List<ActionButton> buttons = new ArrayList<>();
        for (Target target : Target.values()) {
            // "Anything" (Groundworker's level-3 verb, "Clears Anything") only makes sense
            // for a Clear job, and only once the Helper has actually earned it.
            if (target == Target.ANY_EARTH
                    && !(taskType == TaskType.CLEAR && specialization == Specialization.GROUNDWORKER && level >= 3)) {
                continue;
            }
            buttons.add(ActionButton.create(Component.text(target.label()), null, 150,
                    DialogAction.customClick(
                            (view, audience) -> {
                                if (audience instanceof Player p) {
                                    Bukkit.getScheduler().runTask(plugin,
                                            () -> showConfirmStep(p, npc, taskType, target, null, null));
                                }
                            },
                            ClickCallback.Options.builder().build())));
        }

        player.showDialog(Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(Component.text(BuilderNpcService.baseNameOf(npc) + " — Target")).build())
                .type(DialogType.multiAction(buttons).build())));
    }

    /**
     * Quarry-only — how deep to go, chosen before the work area is even marked (see
     * JobExecutionService.dispatchQuarryman for why the actual number only gets validated
     * once the marked footprint is known). No separator/divider construct exists anywhere
     * in the real Dialog API (confirmed against the real jar, 2026-08-20 — DialogBody has
     * only plainMessage/item) — a styled text line is the honest closest substitute, not
     * a true rule.
     */
    /**
     * The one specialised job this Helper has actually unlocked AND picked, or null. Reads
     * the real level-8 Choice record rather than inferring from level alone — an L8+
     * Groundworker who has not decided yet gets no specialised button, matching the
     * picker's own "right-click to choose" flow.
     */
    private TaskType specialisedJobFor(NPC npc, Specialization specialization, int level) {
        if (specialization != Specialization.GROUNDWORKER || level < 8) {
            return null;
        }
        MilestoneChoiceRecord record = choiceStore.find(npc.getUniqueId(), 8);
        if (record == null) {
            return null;
        }
        if (GroundworkerL8Choice.QUARRYMAN.name().equals(record.choice())) {
            return TaskType.QUARRY;
        }
        if (GroundworkerL8Choice.LANDSCAPER.name().equals(record.choice())) {
            return TaskType.LANDSCAPE;
        }
        return null;
    }

    private boolean hasCofferdam(NPC npc, Specialization specialization, int level) {
        if (specialization != Specialization.GROUNDWORKER || level < 16) {
            return false;
        }
        MilestoneChoiceRecord record = choiceStore.find(npc.getUniqueId(), 16);
        return record != null && GroundworkerL16Choice.COFFERDAM.name().equals(record.choice());
    }

    private boolean hasShaftMiner(NPC npc, Specialization specialization, int level) {
        if (specialization != Specialization.GROUNDWORKER || level < 16) {
            return false;
        }
        MilestoneChoiceRecord record = choiceStore.find(npc.getUniqueId(), 16);
        return record != null && GroundworkerL16Choice.SHAFT_MINER.name().equals(record.choice());
    }

    private void showLandscapeConfirmStep(Player player, NPC npc) {
        List<ActionButton> buttons = new ArrayList<>();
        for (LandscapeMode mode : LandscapeMode.values()) {
            buttons.add(ActionButton.create(Component.text(mode.label()), null, 150,
                    DialogAction.customClick(
                            (view, audience) -> {
                                if (audience instanceof Player p) {
                                    Bukkit.getScheduler().runTask(plugin, () -> {
                                        if (mode == LandscapeMode.REDESIGN) {
                                            showRedesignBiomeStep(p, npc);
                                        } else {
                                            regionService.beginLandscapeJob(p, npc, mode, null);
                                        }
                                    });
                                }
                            },
                            ClickCallback.Options.builder().build())));
        }

        player.showDialog(Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(Component.text(
                        BuilderNpcService.baseNameOf(npc) + " — Landscaping")).build())
                .type(DialogType.multiAction(buttons).build())));
    }

    private void showRedesignBiomeStep(Player player, NPC npc) {
        List<ActionButton> buttons = new ArrayList<>();
        for (LandscapeBiome biome : LandscapeBiome.values()) {
            buttons.add(ActionButton.create(Component.text(biome.label()), null, 150,
                    DialogAction.customClick(
                            (view, audience) -> {
                                if (audience instanceof Player p) {
                                    Bukkit.getScheduler().runTask(plugin, () ->
                                            regionService.beginLandscapeJob(p, npc,
                                                    LandscapeMode.REDESIGN, biome));
                                }
                            },
                            ClickCallback.Options.builder().build())));
        }

        player.showDialog(Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(Component.text(
                        BuilderNpcService.baseNameOf(npc) + " — Choose Biome")).build())
                .type(DialogType.multiAction(buttons).build())));
    }

    /** Pathfinding step 1 of 4 (style, width, lighting, climb) — the same one-button-per-option dialogs as Landscaping. */
    private void showPathStyleStep(Player player, NPC npc) {
        List<ActionButton> buttons = new ArrayList<>();
        for (PathStyle style : PathStyle.values()) {
            buttons.add(pathButton(style.label(), p -> showPathWidthStep(p, npc, style)));
        }
        player.showDialog(Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(Component.text(
                        BuilderNpcService.baseNameOf(npc) + " — Pathfinding: Style")).build())
                .type(DialogType.multiAction(buttons).build())));
    }

    private void showPathWidthStep(Player player, NPC npc, PathStyle style) {
        List<ActionButton> buttons = new ArrayList<>();
        for (int width : PathWidths.OPTIONS) {
            buttons.add(pathButton(PathWidths.label(width), p -> showPathLightingStep(p, npc, style, width)));
        }
        player.showDialog(Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(Component.text(
                                BuilderNpcService.baseNameOf(npc) + " — Pathfinding: Width"))
                        .body(List.of(DialogBody.plainMessage(Component.text(style.label(), NamedTextColor.GOLD))))
                        .build())
                .type(DialogType.multiAction(buttons).build())));
    }

    private void showPathLightingStep(Player player, NPC npc, PathStyle style, int width) {
        List<ActionButton> buttons = new ArrayList<>();
        for (PathLighting lighting : PathLighting.values()) {
            buttons.add(pathButton(lighting.label(), p -> showPathClimbStep(p, npc, style, width, lighting)));
        }
        player.showDialog(Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(Component.text(
                                BuilderNpcService.baseNameOf(npc) + " — Pathfinding: Lighting"))
                        .body(List.of(DialogBody.plainMessage(Component.text(
                                style.label() + ", " + PathWidths.label(width) + " wide", NamedTextColor.GOLD))))
                        .build())
                .type(DialogType.multiAction(buttons).build())));
    }

    private void showPathClimbStep(Player player, NPC npc, PathStyle style, int width, PathLighting lighting) {
        List<ActionButton> buttons = new ArrayList<>();
        for (com.houseofel.builder.pathfinder.PathClimb climb : com.houseofel.builder.pathfinder.PathClimb.values()) {
            buttons.add(pathButton(climb.label(), p -> {
                // Recheck the unlock: the Helper may have been respecced while the dialog was open.
                if (!PathfinderAccess.isUnlocked(choiceStore, npc, levelService.specializationOf(npc),
                        levelService.levelOf(npc))) return;
                regionService.beginPathfinderJob(p, npc, style, width, lighting, climb);
            }));
        }
        StringBuilder body = new StringBuilder(style.label() + ", " + PathWidths.label(width) + " wide, lighting: "
                + lighting.label());
        for (com.houseofel.builder.pathfinder.PathClimb climb : com.houseofel.builder.pathfinder.PathClimb.values()) {
            body.append("\n").append(climb.label()).append(": ").append(climb.blurb());
        }
        player.showDialog(Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(Component.text(
                                BuilderNpcService.baseNameOf(npc) + " — Pathfinding: Climb"))
                        .body(List.of(DialogBody.plainMessage(Component.text(body.toString(), NamedTextColor.GOLD))))
                        .build())
                .type(DialogType.multiAction(buttons).build())));
    }

    private ActionButton pathButton(String label, java.util.function.Consumer<Player> next) {
        return ActionButton.create(Component.text(label), null, 150,
                DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player p) {
                        Bukkit.getScheduler().runTask(plugin, () -> { if (p.isOnline()) next.accept(p); });
                    }
                }, ClickCallback.Options.builder().build()));
    }

    private void showDepthStep(Player player, NPC npc, Target target, TaskType taskType) {
        String jobLabel = taskType == TaskType.SHAFT_MINER ? "Shaft Mining" : "Quarrying";
        Component depthTitle = Component.text("— Depth —", NamedTextColor.GOLD).decorate(TextDecoration.BOLD);
        ActionButton levelButton = ActionButton.create(Component.text("Level"),
                Component.text("Type how many blocks deep to go."), 150,
                DialogAction.customClick(
                        (view, audience) -> {
                            if (audience instanceof Player p) {
                                Bukkit.getScheduler().runTask(plugin, () -> showDepthLevelStep(p, npc, target, taskType));
                            }
                        },
                        ClickCallback.Options.builder().build()));
        ActionButton coordinatesButton = ActionButton.create(Component.text("Coordinates"),
                Component.text("Type the exact Y coordinate to dig down to."), 150,
                DialogAction.customClick(
                        (view, audience) -> {
                            if (audience instanceof Player p) {
                                Bukkit.getScheduler().runTask(plugin, () -> showDepthCoordinateStep(p, npc, target, taskType));
                            }
                        },
                        ClickCallback.Options.builder().build()));

        player.showDialog(Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(Component.text(BuilderNpcService.baseNameOf(npc) + " — " + jobLabel))
                        .body(List.of(DialogBody.plainMessage(depthTitle)))
                        .build())
                .type(DialogType.multiAction(List.of(levelButton, coordinatesButton)).build())));
    }

    private void showDepthLevelStep(Player player, NPC npc, Target target, TaskType taskType) {
        String jobLabel = taskType == TaskType.SHAFT_MINER ? "Shaft Mining" : "Quarrying";
        player.showDialog(Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(Component.text(BuilderNpcService.baseNameOf(npc) + " — " + jobLabel + " Depth (Level)"))
                        .inputs(List.of(DialogInput.text("levels", Component.text("Blocks deep")).build()))
                        .build())
                .type(DialogType.confirmation(
                        ActionButton.create(Component.text("Next"), null, 150,
                                DialogAction.customClick(
                                        (view, audience) -> {
                                            if (audience instanceof Player p) {
                                                Integer levels = parseDialogInt(p, npc, view.getText("levels"));
                                                if (levels != null) {
                                                    Bukkit.getScheduler().runTask(plugin, () -> {
                                                        if (taskType == TaskType.SHAFT_MINER) {
                                                            regionService.beginJob(p, npc, taskType, target,
                                                                    true, false, levels, null);
                                                        } else {
                                                            showConfirmStep(p, npc, taskType, target, levels, null);
                                                        }
                                                    });
                                                }
                                            }
                                        },
                                        ClickCallback.Options.builder().build())),
                        ActionButton.create(Component.text("Cancel"), null, 150, null)))));
    }

    private void showDepthCoordinateStep(Player player, NPC npc, Target target, TaskType taskType) {
        String jobLabel = taskType == TaskType.SHAFT_MINER ? "Shaft Mining" : "Quarrying";
        player.showDialog(Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(Component.text(BuilderNpcService.baseNameOf(npc) + " — " + jobLabel + " Depth (Coordinates)"))
                        .inputs(List.of(DialogInput.text("targetY", Component.text("Target Y coordinate")).build()))
                        .build())
                .type(DialogType.confirmation(
                        ActionButton.create(Component.text("Next"), null, 150,
                                DialogAction.customClick(
                                        (view, audience) -> {
                                            if (audience instanceof Player p) {
                                                Integer targetY = parseDialogInt(p, npc, view.getText("targetY"));
                                                if (targetY != null) {
                                                    Bukkit.getScheduler().runTask(plugin, () -> {
                                                        if (taskType == TaskType.SHAFT_MINER) {
                                                            regionService.beginJob(p, npc, taskType, target,
                                                                    true, false, null, targetY);
                                                        } else {
                                                            showConfirmStep(p, npc, taskType, target, null, targetY);
                                                        }
                                                    });
                                                }
                                            }
                                        },
                                        ClickCallback.Options.builder().build())),
                        ActionButton.create(Component.text("Cancel"), null, 150, null)))));
    }

    /**
     * Text-input responses arrive as a raw, unvalidated String (confirmed against the
     * real Dialog API — no numeric-only field exists) — this parses it, or messages the
     * player and returns null on anything non-numeric, same defensive shape as the
     * boolean-response handling in {@link #onSubmit}.
     */
    private Integer parseDialogInt(Player player, NPC npc, String rawText) {
        if (rawText != null) {
            try {
                return Integer.parseInt(rawText.trim());
            } catch (NumberFormatException ignored) {
                // Falls through to the message below.
            }
        }
        player.sendMessage(Component.text(
                BuilderNpcService.baseNameOf(npc) + ": That's not a whole number — try again.", NamedTextColor.RED));
        return null;
    }

    private static List<DialogBody> selectedTargetBody(Target target) {
        if (!target.isSpecificBlock()) return List.of();
        var description = DialogBody.plainMessage(Component.text(target.label()));
        // Some mineable blocks have no inventory item (for example piston heads).
        if (!target.specificMaterial().isItem()) return List.of(description);
        return List.of(DialogBody.item(new ItemStack(target.specificMaterial()), description, false, true, 16, 16));
    }

    private void showConfirmStep(Player player, NPC npc, TaskType taskType, Target target,
                                  Integer requestedLevels, Integer requestedTargetY) {
        if (taskType == TaskType.CLEAR && !validateClearingPick(player, npc, target)) return;
        player.showDialog(Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(Component.text(
                                BuilderNpcService.baseNameOf(npc) + " — " + taskType.label() + " " + target.label()))
                        .body(selectedTargetBody(target))
                        .inputs(List.of(
                                DialogInput.bool("surfaceOnly", Component.text("Surface Only")).initial(true).build(),
                                DialogInput.bool("storeInChest", Component.text("Store in Chest")).initial(true).build()
                        ))
                        .build())
                .type(DialogType.confirmation(
                        ActionButton.create(Component.text("Send to Work"), null, 150,
                                DialogAction.customClick(
                                        (view, audience) -> {
                                            if (audience instanceof Player p) {
                                                onSubmit(p, npc, taskType, target, view, requestedLevels, requestedTargetY);
                                            }
                                        },
                                        ClickCallback.Options.builder().build())),
                        ActionButton.create(Component.text("Cancel"), null, 150, null)))));
    }

    private void onSubmit(Player player, NPC npc, TaskType taskType, Target target, DialogResponseView view,
                           Integer requestedLevels, Integer requestedTargetY) {
        boolean surfaceOnly = Boolean.TRUE.equals(view.getBoolean("surfaceOnly"));
        boolean storeInChest = Boolean.TRUE.equals(view.getBoolean("storeInChest"));

        // beginJob() hands out an item and drives the region-selection flow — run it on
        // the main thread like every other dialog-triggered Bukkit call here.
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline()) return;
            if (taskType == TaskType.CLEAR && !validateClearingPick(player, npc, target)) return;
            regionService.beginJob(player, npc, taskType, target, storeInChest, surfaceOnly,
                    requestedLevels, requestedTargetY);
        });
    }
}
