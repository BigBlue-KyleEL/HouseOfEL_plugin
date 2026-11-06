package com.houseofel.builder.job;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;

/** Reads and writes one YAML file per Helper's paused/in-progress job, under the plugin's data folder. */
final class JobStateStore {

    private final File jobsFolder;
    private final Logger logger;

    JobStateStore(Plugin plugin) {
        this.jobsFolder = new File(plugin.getDataFolder(), "jobs");
        this.logger = plugin.getLogger();
    }

    void save(JobState state) {
        try {
            SafeFiles.write(fileFor(state.npcId).toPath(), encode(state).saveToString());
        } catch (IOException e) {
            logger.warning("Couldn't save job state for NPC #" + state.npcId + ": " + e.getMessage());
        }
    }

    static YamlConfiguration encode(JobState state) {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("jobType", state.jobType.name());
        yaml.set("npcId", state.npcId);
        yaml.set("playerId", state.playerId.toString());
        yaml.set("worldName", state.worldName);
        yaml.set("minX", state.minX);
        yaml.set("maxX", state.maxX);
        yaml.set("minZ", state.minZ);
        yaml.set("maxZ", state.maxZ);
        yaml.set("storeInChest", state.storeInChest);
        yaml.set("processedCells", state.processedCells);
        yaml.set("clearedCells", state.clearedCells);
        yaml.set("deposited", state.deposited);
        for (var entry : state.carried.entrySet()) {
            yaml.set("carried." + entry.getKey(), entry.getValue());
        }
        // Shared between both job types since Quarryman's own Phase D fluid-handling
        // reuses Bulkhead's plug/sponge mechanism, not Clear-only any more.
        yaml.set("bulkheadPlugs", state.bulkheadPlugs);
        if (state.jobType == JobType.CLEAR) {
            yaml.set("minY", state.minY);
            yaml.set("maxY", state.maxY);
            yaml.set("target", state.target);
            yaml.set("targetMaterial", state.targetMaterial);
            yaml.set("surfaceOnly", state.surfaceOnly);
            yaml.set("restoresTopsoil", state.restoresTopsoil);
            yaml.set("topsoilOnly", state.topsoilOnly);
            yaml.set("passNumber", state.passNumber);
            yaml.set("clearedThisPass", state.clearedThisPass);
            yaml.set("skippedThisPass", state.skippedThisPass);
            yaml.set("skippedNoPath", state.skippedNoPath);
            yaml.set("skippedTimeout", state.skippedTimeout);
        } else if (state.jobType == JobType.QUARRY) {
            yaml.set("topY", state.topY);
            yaml.set("requestedDepth", state.requestedDepth);
            yaml.set("stepsAlongX", state.stepsAlongX);
            yaml.set("stepDirection", state.stepDirection);
        } else if (state.jobType == JobType.SHAFT_MINER) {
            yaml.set("topY", state.topY);
            yaml.set("requestedDepth", state.requestedDepth);
        } else if (state.jobType == JobType.LANDSCAPE) {
            yaml.set("minY", state.minY);
            yaml.set("maxY", state.maxY);
            yaml.set("landscapeMode", state.landscapeMode);
            yaml.set("landscapeBiome", state.landscapeBiome);
            yaml.set("landscapeColumn", state.landscapeColumn);
            yaml.set("landscapePlaced", state.landscapePlaced);
            yaml.set("landscapeTreeCursor", state.landscapeTreeCursor);
            yaml.set("gradientAX", state.gradientAX);
            yaml.set("gradientAZ", state.gradientAZ);
            yaml.set("floatingIsland", state.floatingIsland);
        } else if (state.jobType == JobType.COFFERDAM) {
            yaml.set("minY", state.minY);
            yaml.set("maxY", state.maxY);
            yaml.set("cofferdamPhase", state.cofferdamPhase);
            yaml.set("cofferdamId", state.cofferdamId);
            yaml.set("cofferdamFacing", state.cofferdamFacing);
            yaml.set("cofferdamDoor", state.cofferdamDoor);
            yaml.set("cofferdamDoorX", state.cofferdamDoorX);
            yaml.set("cofferdamDoorY", state.cofferdamDoorY);
            yaml.set("cofferdamDoorZ", state.cofferdamDoorZ);
            yaml.set("cofferdamHasCeiling", state.cofferdamHasCeiling);
            yaml.set("cofferdamFramedEntrance", state.cofferdamFramedEntrance);
            yaml.set("cofferdamManualEntrance", state.cofferdamManualEntrance);
            yaml.set("cofferdamHelperUuid", state.cofferdamHelperUuid);
            yaml.set("buildCursor", state.buildCursor);
            yaml.set("strikeCursor", state.strikeCursor);
            yaml.set("damBlockPositions", state.damBlockPositions);
        } else if (state.jobType == JobType.PATHFINDER) {
            yaml.set("roadNodes", state.roadNodes);
            yaml.set("roadStyle", state.roadStyle);
            yaml.set("roadWidth", state.roadWidth);
            yaml.set("roadLighting", state.roadLighting);
            yaml.set("roadPass", state.roadPass);
            yaml.set("roadCursor", state.roadCursor);
            yaml.set("roadCleared", state.roadCleared);
            yaml.set("roadFilled", state.roadFilled);
            yaml.set("roadPaved", state.roadPaved);
            yaml.set("roadStairs", state.roadStairs);
            yaml.set("roadSlabs", state.roadSlabs);
            yaml.set("roadPillars", state.roadPillars);
            yaml.set("roadRailings", state.roadRailings);
            yaml.set("roadLadders", state.roadLadders);
            yaml.set("roadWalls", state.roadWalls);
            for (var entry : state.roadNeeds.entrySet()) yaml.set("roadNeeds." + entry.getKey(), entry.getValue());
            for (var entry : state.roadUsed.entrySet()) yaml.set("roadUsed." + entry.getKey(), entry.getValue());
            yaml.set("roadSkipped", state.roadSkipped);
            yaml.set("roadTouched", state.roadTouched);
            yaml.set("roadLayout", state.roadLayout);
        }
        yaml.set("chests", state.chests);
        yaml.set("occupiedColumns", state.occupiedColumns);
        yaml.set("anchor", state.anchor);
        yaml.set("lastCubeAnchor", state.lastCubeAnchor);
        yaml.set("rowFoot0", state.rowFoot0);
        yaml.set("rowFoot1", state.rowFoot1);
        yaml.set("cubeUnitIndex", state.cubeUnitIndex);
        yaml.set("rowSign", state.rowSign);
        yaml.set("columnSign", state.columnSign);

        return yaml;
    }

    void delete(int npcId) {
        try {
            SafeFiles.delete(fileFor(npcId).toPath());
        } catch (IOException e) {
            logger.warning("Couldn't delete job state for NPC #" + npcId + ": " + e.getMessage());
        }
    }

    List<JobState> loadAll() {
        List<JobState> states = new ArrayList<>();
        for (Path file : SafeFiles.saves(jobsFolder.toPath(), ".yml")) {
            JobState state = SafeFiles.load(file, JobStateStore::parse, logger, "Job save");
            if (state != null) {
                states.add(state);
            }
        }
        return states;
    }

    private static JobState parse(String text) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(text);
        return decode(yaml);
    }

    static JobState decode(YamlConfiguration yaml) {
            JobState state = new JobState();
            // Defaults to CLEAR (JobType's own field default) when the key is missing —
            // every file written before this field existed has no jobType key at all.
            String jobTypeName = yaml.getString("jobType");
            if (jobTypeName != null) {
                state.jobType = JobType.valueOf(jobTypeName);
            }
            state.npcId = yaml.getInt("npcId");
            state.playerId = UUID.fromString(yaml.getString("playerId"));
            state.worldName = yaml.getString("worldName");
            state.minX = yaml.getInt("minX");
            state.maxX = yaml.getInt("maxX");
            state.minZ = yaml.getInt("minZ");
            state.maxZ = yaml.getInt("maxZ");
            state.storeInChest = yaml.getBoolean("storeInChest");
            state.processedCells = yaml.getLong("processedCells");
            state.clearedCells = yaml.getLong("clearedCells");
            state.deposited = yaml.getLong("deposited");
            if (yaml.isConfigurationSection("carried")) {
                for (String key : yaml.getConfigurationSection("carried").getKeys(false)) {
                    state.carried.put(key, yaml.getInt("carried." + key));
                }
            }
            state.bulkheadPlugs = yaml.getStringList("bulkheadPlugs");
            if (state.jobType == JobType.CLEAR) {
                state.minY = yaml.getInt("minY");
                state.maxY = yaml.getInt("maxY");
                state.target = yaml.getString("target");
                state.targetMaterial = yaml.getString("targetMaterial");
                state.surfaceOnly = yaml.getBoolean("surfaceOnly");
                state.restoresTopsoil = yaml.getBoolean("restoresTopsoil");
                state.topsoilOnly = yaml.getBoolean("topsoilOnly");
                state.passNumber = yaml.getInt("passNumber", 1);
                state.clearedThisPass = yaml.getLong("clearedThisPass");
                state.skippedThisPass = yaml.getLong("skippedThisPass");
                state.skippedNoPath = yaml.getLong("skippedNoPath");
                state.skippedTimeout = yaml.getLong("skippedTimeout");
            } else if (state.jobType == JobType.QUARRY) {
                state.topY = yaml.getInt("topY");
                state.requestedDepth = yaml.getInt("requestedDepth");
                state.stepsAlongX = yaml.getBoolean("stepsAlongX");
                state.stepDirection = yaml.getInt("stepDirection");
            } else if (state.jobType == JobType.SHAFT_MINER) {
                state.topY = yaml.getInt("topY");
                state.requestedDepth = yaml.getInt("requestedDepth");
            } else if (state.jobType == JobType.LANDSCAPE) {
                state.minY = yaml.getInt("minY");
                state.maxY = yaml.getInt("maxY");
                state.landscapeMode = yaml.getString("landscapeMode");
                state.landscapeBiome = yaml.getString("landscapeBiome");
                state.landscapeColumn = yaml.getInt("landscapeColumn");
                state.landscapePlaced = yaml.getInt("landscapePlaced");
                state.landscapeTreeCursor = yaml.getInt("landscapeTreeCursor", -1);
                state.gradientAX = yaml.getInt("gradientAX");
                state.gradientAZ = yaml.getInt("gradientAZ");
                state.floatingIsland = yaml.getBoolean("floatingIsland");
            } else if (state.jobType == JobType.COFFERDAM) {
                state.minY = yaml.getInt("minY");
                state.maxY = yaml.getInt("maxY");
                state.cofferdamPhase = yaml.getString("cofferdamPhase");
                state.cofferdamId = yaml.getString("cofferdamId");
                state.cofferdamFacing = yaml.getString("cofferdamFacing");
                state.cofferdamDoor = yaml.getString("cofferdamDoor");
                state.cofferdamDoorX = yaml.contains("cofferdamDoorX") ? yaml.getInt("cofferdamDoorX") : null;
                state.cofferdamDoorY = yaml.contains("cofferdamDoorY") ? yaml.getInt("cofferdamDoorY") : null;
                state.cofferdamDoorZ = yaml.contains("cofferdamDoorZ") ? yaml.getInt("cofferdamDoorZ") : null;
                state.cofferdamHasCeiling = yaml.getBoolean("cofferdamHasCeiling", true);
                state.cofferdamFramedEntrance = yaml.getBoolean("cofferdamFramedEntrance", false);
                state.cofferdamManualEntrance = yaml.getBoolean("cofferdamManualEntrance", false);
                state.cofferdamHelperUuid = yaml.getString("cofferdamHelperUuid");
                state.buildCursor = yaml.getInt("buildCursor");
                state.strikeCursor = yaml.getInt("strikeCursor");
                state.damBlockPositions = yaml.getStringList("damBlockPositions");
            } else if (state.jobType == JobType.PATHFINDER) {
                state.roadNodes = yaml.getStringList("roadNodes");
                state.roadStyle = yaml.getString("roadStyle");
                state.roadWidth = yaml.getInt("roadWidth", 1);
                state.roadLighting = yaml.getString("roadLighting");
                state.roadPass = yaml.getInt("roadPass", 1);
                state.roadCursor = yaml.getInt("roadCursor");
                state.roadCleared = yaml.getLong("roadCleared");
                state.roadFilled = yaml.getLong("roadFilled");
                state.roadPaved = yaml.getLong("roadPaved");
                state.roadStairs = yaml.getLong("roadStairs");
                state.roadSlabs = yaml.getLong("roadSlabs");
                state.roadPillars = yaml.getLong("roadPillars");
                state.roadRailings = yaml.getLong("roadRailings");
                state.roadLadders = yaml.getLong("roadLadders");
                state.roadWalls = yaml.getLong("roadWalls");
                for (String section : new String[]{"roadNeeds", "roadUsed"}) {
                    if (!yaml.isConfigurationSection(section)) continue;
                    var into = section.equals("roadNeeds") ? state.roadNeeds : state.roadUsed;
                    for (String key : yaml.getConfigurationSection(section).getKeys(false)) {
                        into.put(key, yaml.getInt(section + "." + key));
                    }
                }
                state.roadSkipped = yaml.getStringList("roadSkipped");
                state.roadTouched = yaml.getString("roadTouched");
                state.roadLayout = yaml.getInt("roadLayout", 1);
            }
            state.chests = yaml.getStringList("chests");
            state.occupiedColumns = yaml.getStringList("occupiedColumns");
            state.anchor = yaml.getString("anchor");
            state.lastCubeAnchor = yaml.getString("lastCubeAnchor");
            state.rowFoot0 = yaml.getString("rowFoot0");
            state.rowFoot1 = yaml.getString("rowFoot1");
            state.cubeUnitIndex = yaml.getInt("cubeUnitIndex");
            state.rowSign = yaml.getInt("rowSign");
            state.columnSign = yaml.getInt("columnSign");
            return state;
    }

    private File fileFor(int npcId) {
        return new File(jobsFolder, npcId + ".yml");
    }
}
