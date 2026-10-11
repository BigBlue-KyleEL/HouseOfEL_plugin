package com.houseofel.builder.job;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Everything needed to resume one Helper's Clearing job — either later in the same
 * server session (a chat "go") or after a full restart. Locations are stored as plain
 * "x,y,z" strings rather than Bukkit types, since this is what actually round-trips
 * through YAML.
 */
final class JobState {

    /** Which concrete job this belongs to — defaults to CLEAR so every file written before this field existed still loads correctly. */
    JobType jobType = JobType.CLEAR;

    int npcId;
    UUID playerId;
    String worldName;
    int minX;
    int maxX;
    int minY;
    int maxY;
    int minZ;
    int maxZ;
    String target;
    /** Present only for SPECIFIC_BLOCK; legacy target names need no material. */
    String targetMaterial;
    boolean surfaceOnly;
    /** Landscaper (Groundworker L8 option B): this Clear job also restores topsoil when it finishes. */
    boolean restoresTopsoil;
    /** Standalone landscaping: skips clearing entirely and goes straight to the topsoil pass. */
    boolean topsoilOnly;
    boolean storeInChest;

    // Quarryman-only dig-order parameters — meaningful only when jobType == QUARRY.
    // Combined with minX/maxX/minZ/maxZ above, these are the exact inputs
    // QuarrymanJobTask.buildDigOrder() needs to regenerate an identical dig order
    // deterministically, so processedCells (below) is all that's needed to fast-forward
    // it — the queue itself never needs to be serialized.
    int topY;
    int requestedDepth;
    boolean stepsAlongX;
    int stepDirection;

    String landscapeMode;
    String landscapeBiome;
    int landscapeColumn;
    int landscapePlaced;
    int landscapeTreeCursor = -1;
    int gradientAX;
    int gradientAZ;
    boolean floatingIsland;

    // Cofferdam-only (Groundworker L16 option A).
    String cofferdamPhase;
    String cofferdamId;
    String cofferdamFacing;
    String cofferdamDoor;
    Integer cofferdamDoorX;
    Integer cofferdamDoorY;
    Integer cofferdamDoorZ;
    boolean cofferdamManualEntrance;
    boolean cofferdamFramedEntrance; // Older structures retain their original entrance.
    boolean cofferdamHasCeiling = true; // Legacy jobs retain their original closed shell.
    String cofferdamHelperUuid;
    int buildCursor;
    int strikeCursor;
    List<String> damBlockPositions = new ArrayList<>();

    // Pathfinder road (Groundworker L16 Pathfinder, Phase 2). The route is stored exactly
    // as previewed (RouteCodec lines) and never re-planned; roadPass + roadCursor say where
    // in the three passes the Helper is.
    List<String> roadNodes = new ArrayList<>();
    String roadStyle;
    int roadWidth;
    String roadLighting;
    int roadPass = 1;
    int roadCursor;
    long roadCleared;
    long roadFilled;
    long roadPaved;
    long roadStairs;
    long roadSlabs;
    long roadPillars;
    long roadRailings;
    long roadLadders;
    long roadWalls;
    /** Real materials (layout 6+): what the road needs per part, and what it has used. */
    Map<String, Integer> roadNeeds = new LinkedHashMap<>();
    Map<String, Integer> roadUsed = new LinkedHashMap<>();
    List<String> roadSkipped = new ArrayList<>();
    /** Which rows near the walkway each column has already been credited Toil for (Base64). */
    String roadTouched;
    /** What the cursor means: 1 = Phase 2 (absent in its saves), 2 = Phase 3, 3 = pass 2 backwards (see PassOrder). */
    int roadLayout = 1;

    long processedCells;
    long clearedCells;
    long deposited;
    int passNumber = 1;
    long clearedThisPass;
    long skippedThisPass;
    long skippedNoPath;
    long skippedTimeout;

    Map<String, Integer> carried = new LinkedHashMap<>();

    // Plugged fluid-breach sources awaiting the settle timer, or left over from a
    // restart/cancel mid-wait — see ClearJobTask.resume()'s stray-plug cleanup.
    List<String> bulkheadPlugs = new ArrayList<>();

    // Storage layout — only meaningful when storeInChest is true. See JobStorage's
    // persistence accessors for what each of these drives.
    List<String> chests = new ArrayList<>();
    List<String> occupiedColumns = new ArrayList<>();
    String anchor;
    String lastCubeAnchor;
    String rowFoot0;
    String rowFoot1;
    int cubeUnitIndex;
    int rowSign;
    int columnSign;
}
