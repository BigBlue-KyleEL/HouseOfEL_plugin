package com.houseofel.blueprint;

/** One SyncmaticaPaper placement, as read from placements.json. */
record Placement(String id, String displayName, String fileName,
                 int x, int y, int z, String dimension,
                 String rotation, String mirror,
                 String ownerUuid, String ownerName) {

    boolean hasOrigin(int ox, int oy, int oz) {
        return x == ox && y == oy && z == oz;
    }

    boolean isUnrotated() {
        return "NONE".equals(rotation) && "NONE".equals(mirror);
    }

    String originText() {
        return x + " " + y + " " + z;
    }
}
