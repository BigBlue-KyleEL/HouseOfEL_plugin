package com.houseofel.builder;

import com.houseofel.builder.antigrind.DailyTaperStore;
import com.houseofel.builder.antigrind.FreshLedger;
import com.houseofel.builder.antigrind.FreshPlacementListener;
import com.houseofel.builder.antigrind.PresenceActivityListener;
import com.houseofel.builder.antigrind.PresenceTracker;
import com.houseofel.builder.antigrind.RedundancyTracker;
import com.houseofel.builder.antigrind.VarietyTracker;
import com.houseofel.builder.choice.MilestoneChoiceService;
import com.houseofel.builder.choice.MilestoneChoiceStore;
import com.houseofel.builder.command.BuilderCommand;
import com.houseofel.builder.death.DeathRecordStore;
import com.houseofel.builder.death.HelperDeathListener;
import com.houseofel.builder.death.LedgerExpiryTask;
import com.houseofel.builder.death.RecruitmentCost;
import com.houseofel.builder.death.WorkLedgerBook;
import com.houseofel.builder.death.WorkLedgerRecoveryListener;
import com.houseofel.builder.gui.BedrockJobForm;
import com.houseofel.builder.gui.ForkScreenHandler;
import com.houseofel.builder.gui.JavaJobDialog;
import com.houseofel.builder.gui.JobWizardHandler;
import com.houseofel.builder.gui.MilestoneChoiceDialog;
import com.houseofel.builder.gui.MilestoneChoiceForm;
import com.houseofel.builder.job.JobExecutionService;
import com.houseofel.builder.job.JobFallProtectionListener;
import com.houseofel.builder.job.JobManager;
import com.houseofel.builder.job.JobNotificationListener;
import com.houseofel.builder.job.SpongeAbsorptionDiagnosticListener;
import com.houseofel.builder.npc.BuilderNpcListener;
import com.houseofel.builder.npc.BuilderNpcService;
import com.houseofel.builder.npc.CitizensReadyListener;
import com.houseofel.builder.npc.HelperCommandListener;
import com.houseofel.builder.npc.HelperLevelService;
import com.houseofel.builder.npc.HelperStatusListener;
import com.houseofel.builder.npc.summon.HelperSummonListener;
import com.houseofel.builder.npc.summon.HelperSummonService;
import com.houseofel.builder.npc.MilestoneChoiceRespecListener;
import com.houseofel.builder.npc.Specialization;
import com.houseofel.builder.npc.SpecializationDialog;
import com.houseofel.builder.npc.SpecializationForm;
import com.houseofel.builder.pathfinder.PathfinderService;
import com.houseofel.builder.stakeout.StakeOutPreviews;
import com.houseofel.core.border.RectBorderService;
import org.bukkit.Location;
import com.houseofel.builder.region.RegionConfirmListener;
import com.houseofel.builder.region.RegionSelectionService;
import com.houseofel.builder.region.SurveyorListener;
import com.houseofel.builder.region.SurveyorRod;
import com.houseofel.builder.timing.HelperTempo;
import com.houseofel.builder.title.HelperTitleService;
import com.houseofel.builder.toil.ToilDatabase;
import com.houseofel.core.HELCore;
import com.houseofel.core.gui.GuiCapabilityService;
import com.houseofel.core.gui.ScreenService;
import net.citizensnpcs.api.CitizensAPI;
import net.citizensnpcs.api.npc.NPC;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * HEL-Builder — Helper NPC (builder/gatherer companion) systems.
 */
public final class HELBuilder extends JavaPlugin {

    private com.houseofel.builder.visual.HelperVisuals helperVisuals = com.houseofel.builder.visual.HelperVisuals.NONE;
    private JobManager jobManager;
    private ToilDatabase toilDatabase;
    private HelperLevelService levelService;
    private BukkitTask ledgerExpiryTask;
    private StakeOutPreviews stakeOuts;
    private PathfinderService pathfinder;

    @Override
    public void onEnable() {
        // The framework asks for its 1.45x lifetime throughput cap to be asserted at
        // runtime rather than trusted. Scoped to the chassis levers only — the dig-speed
        // curve is a known deviation, see HelperTempo — so this still catches accidental
        // drift in the parts that are meant to stay compliant.
        String throughputBreach = HelperTempo.checkChassisThroughputCap();
        if (throughputBreach != null) {
            getLogger().warning(throughputBreach);
        }

        saveDefaultConfig();
        toilDatabase = new ToilDatabase(this);
        DeathRecordStore deathRecordStore = new DeathRecordStore(toilDatabase, getLogger());
        MilestoneChoiceStore choiceStore = new MilestoneChoiceStore(toilDatabase, getLogger());
        DailyTaperStore dailyTaperStore = new DailyTaperStore(toilDatabase, getLogger());
        VarietyTracker varietyTracker = new VarietyTracker();
        PresenceTracker presenceTracker = new PresenceTracker();
        RedundancyTracker redundancyTracker = new RedundancyTracker(getLogger());
        FreshLedger freshLedger = new FreshLedger();
        HelperTitleService titleService = new HelperTitleService();
        levelService = new HelperLevelService(this, toilDatabase, titleService, deathRecordStore,
                choiceStore, varietyTracker, presenceTracker, dailyTaperStore);
        MilestoneChoiceService choiceService = new MilestoneChoiceService(deathRecordStore, choiceStore, levelService);
        RecruitmentCost recruitmentCost = new RecruitmentCost(deathRecordStore);
        BuilderNpcService npcService = new BuilderNpcService(levelService, titleService, recruitmentCost, deathRecordStore);
        WorkLedgerBook ledgerBook = new WorkLedgerBook(this);
        SurveyorRod rod = new SurveyorRod(this);
        jobManager = new JobManager(this, levelService, redundancyTracker, freshLedger);
        if (getConfig().getBoolean("helpers.custom-model.enabled", false)
                && getServer().getPluginManager().isPluginEnabled("BetterModel")) {
            helperVisuals = new com.houseofel.builder.visual.GroundworkerModelService(
                    this, npcService, levelService, deathRecordStore, jobManager);
        } else {
            getCommand("helpermodel").setExecutor((sender, command, label, args) -> {
                sender.sendMessage("Groundworker custom models are disabled or BetterModel is unavailable."); return true;
            });
        }
        levelService.setVisuals(helperVisuals);
        jobManager.setVisuals(helperVisuals);
        JobExecutionService jobExecutionService = new JobExecutionService(this, jobManager, levelService,
                deathRecordStore, redundancyTracker, freshLedger, choiceStore);
        RegionSelectionService regionService = new RegionSelectionService(this, rod, jobExecutionService);
        JavaJobDialog javaDialog = new JavaJobDialog(this, regionService, deathRecordStore, choiceStore, levelService);
        BedrockJobForm bedrockForm = new BedrockJobForm(this, regionService, deathRecordStore, choiceStore, levelService);
        HELCore core = (HELCore) getServer().getPluginManager().getPlugin("HEL-Core");
        GuiCapabilityService capabilityService = core.getCapabilityService();
        ScreenService screenService = core.getScreenService();

        getServer().getPluginManager().registerEvents(
                new com.houseofel.builder.gui.ChestChecklist(this, jobManager, screenService, capabilityService), this);
        stakeOuts = new StakeOutPreviews(this);
        getServer().getPluginManager().registerEvents(stakeOuts, this);
        RectBorderService rectBorder = core.getRectBorderService();
        pathfinder = new PathfinderService(this, jobManager, stakeOuts, rod, (world, x, z) -> {
            if (!world.getWorldBorder().isInside(new Location(world, x + 0.5, 0, z + 0.5))) return false;
            // Read live: HEL-Core owns the rectangle and it only applies in its one world.
            return rectBorder == null || !rectBorder.isEnabled() || !world.getName().equals(rectBorder.worldName())
                    || rectBorder.math().contains(x + 0.5, z + 0.5);
        });
        getServer().getPluginManager().registerEvents(pathfinder, this);
        regionService.setPathfinder(pathfinder);
        pathfinder.setBuilder(jobExecutionService, regionService::beginChestSelection);
        com.houseofel.builder.job.PathfinderJobTask.setGhosts(stakeOuts, pathfinder::previewLook);
        com.houseofel.builder.job.PathfinderJobTask.setChestPicker(new com.houseofel.builder.job.PathfinderJobTask.ChestPicker() {
            @Override
            public void pick(org.bukkit.entity.Player player, NPC npc, java.util.function.Predicate<org.bukkit.block.Block> onChest) {
                regionService.beginChestSelection(player, npc, onChest);
            }

            @Override
            public void drop(org.bukkit.entity.Player player) {
                regionService.dropChestSelection(player);
            }
        });
        ForkScreenHandler forkScreens = new ForkScreenHandler(this, screenService, capabilityService);
        getServer().getPluginManager().registerEvents(forkScreens, this);

        var naming = new com.houseofel.builder.npc.RecruitmentNameFlow(this,npcService,forkScreens);
        getServer().getPluginManager().registerEvents(naming,this);
        SpecializationDialog specializationDialog = new SpecializationDialog(this, npcService, forkScreens,naming);
        SpecializationForm specializationForm = new SpecializationForm(this, npcService,naming);
        MilestoneChoiceDialog choiceDialog = new MilestoneChoiceDialog(this, choiceStore, choiceService, forkScreens);
        MilestoneChoiceForm choiceForm = new MilestoneChoiceForm(this, choiceStore, choiceService);

        JobWizardHandler wizardHandler = new JobWizardHandler(this, screenService,
                regionService, deathRecordStore, choiceStore, levelService);
        screenService.setDispatchHandler((player, screenId, action, values) -> {
            if (ForkScreenHandler.handles(screenId)) forkScreens.onDispatch(player, screenId, action, values);
            else wizardHandler.onDispatch(player, screenId, action, values);
        });
        getServer().getPluginManager().registerEvents(wizardHandler, this);

        BuilderCommand builderCommand = new BuilderCommand(specializationDialog, specializationForm,
                regionService, levelService, screenService, wizardHandler, jobManager);
        getCommand("builder").setExecutor(builderCommand);
        getCommand("builder").setTabCompleter(builderCommand);
        getServer().getPluginManager().registerEvents(
                new BuilderNpcListener(capabilityService, screenService, npcService, levelService,
                        javaDialog, bedrockForm, wizardHandler, jobManager,
                        choiceStore, choiceDialog, choiceForm, regionService), this);
        getServer().getPluginManager().registerEvents(
                new HelperCommandListener(this, npcService, jobManager), this);
        getServer().getPluginManager().registerEvents(
                new HelperStatusListener(this, npcService, levelService, deathRecordStore, choiceStore), this);
        getServer().getPluginManager().registerEvents(new HelperSummonListener(this, npcService, deathRecordStore,
                new HelperSummonService(this, jobManager, deathRecordStore)), this);
        getServer().getPluginManager().registerEvents(
                new MilestoneChoiceRespecListener(this, npcService, levelService, choiceStore, choiceDialog, choiceForm), this);
        getServer().getPluginManager().registerEvents(new SurveyorListener(rod, regionService), this);
        getServer().getPluginManager().registerEvents(new RegionConfirmListener(this, regionService), this);
        getServer().getPluginManager().registerEvents(new JobNotificationListener(jobManager), this);
        getServer().getPluginManager().registerEvents(new JobFallProtectionListener(jobManager), this);
        getServer().getPluginManager().registerEvents(
                new com.houseofel.builder.job.HelperPresenceListener(jobManager, getLogger()), this);
        getServer().getPluginManager().registerEvents(
                new HelperDeathListener(this, npcService, levelService, deathRecordStore, ledgerBook), this);
        getServer().getPluginManager().registerEvents(
                new WorkLedgerRecoveryListener(this, ledgerBook, deathRecordStore), this);
        getServer().getPluginManager().registerEvents(new FreshPlacementListener(freshLedger), this);
        getServer().getPluginManager().registerEvents(new PresenceActivityListener(this, presenceTracker), this);
        getServer().getPluginManager().registerEvents(new SpongeAbsorptionDiagnosticListener(this), this);

        ledgerExpiryTask = LedgerExpiryTask.start(this, deathRecordStore, levelService);

        // Citizens loads its NPC registry AFTER plugins enable, so neither this nor
        // resumeAllOnEnable() can run inline here — at this point the registry is still
        // empty. CitizensEnableEvent fires once its NPCs are actually loaded; both wait
        // for it, combined into one callback so there's only one fire-once listener
        // instead of two. (Confirmed live 2026-08-21: resumeAllOnEnable() used to be
        // called inline right here, which meant CitizensAPI.getNPCRegistry().getById(...)
        // always returned null for every saved job on every boot — resume was silently a
        // no-op in production the whole time. Do not move this back to an inline call.)
        getServer().getPluginManager().registerEvents(
                new CitizensReadyListener(() -> {
                    jobManager.resumeAllOnEnable();
                    refreshHelperTitles(npcService, levelService, titleService);
                }), this);

        getLogger().info("HEL-Builder enabled.");
    }

    /**
     * Citizens persists the titled name itself, so titles already survive a restart —
     * this pass is a cheap self-heal for the cases that wouldn't: a Helper that predates
     * titles entirely, or one whose title text changed in {@code TitleLadder} since it
     * last levelled. Skips the write when the name already matches.
     *
     * <p>Also carries Death Policy's master switch for every already-leveled Helper: a
     * freshly created NPC gets {@code setProtected(false)} directly in
     * {@code BuilderNpcService#spawnHelper}, but Bartholomew/Thaddeus/Montgomery predate
     * that and need it applied here, once, on the same boot-time pass that already walks
     * every Helper.
     */
    private void refreshHelperTitles(BuilderNpcService npcService, HelperLevelService levelService,
                                      HelperTitleService titleService) {
        for (NPC npc : CitizensAPI.getNPCRegistry()) {
            if (!npcService.isHelper(npc)) {
                continue;
            }
            npc.setProtected(false);
            // Must precede applyTitle — see ensureBaseName for why order matters here.
            BuilderNpcService.ensureBaseName(npc);
            Specialization specialization = levelService.specializationOf(npc);
            if (specialization != null) {
                titleService.applyTitle(npc, specialization, levelService.levelOf(npc));
            }
        }
    }

    @Override
    public void onDisable() {
        // Before anything else: put every ghost block back and release planning chunk tickets.
        if (pathfinder != null) pathfinder.shutdown();
        if (stakeOuts != null) stakeOuts.closeAll();
        helperVisuals.close();
        if (ledgerExpiryTask != null) {
            ledgerExpiryTask.cancel();
        }
        if (jobManager != null) {
            jobManager.saveAllOnDisable();
        }
        if (levelService != null) {
            levelService.flushProgress();
        }
        if (toilDatabase != null) {
            toilDatabase.close();
        }
        getLogger().info("HEL-Builder disabled.");
    }
}
