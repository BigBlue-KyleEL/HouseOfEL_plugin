package com.houseofel.blueprint;

/** One blueprint tile from tiles.json. Origin = the tile's min corner; size in blocks. */
record Tile(String id, int ox, int oy, int oz, int sx, int sy, int sz,
            String dimension, String pack, String packUuid) {

    double centreX() {
        return ox + sx / 2.0;
    }

    double centreY() {
        return oy + sy / 2.0;
    }

    double centreZ() {
        return oz + sz / 2.0;
    }

    String originText() {
        return ox + " " + oy + " " + oz;
    }
}
