package com.houseofel.blueprint;

/**
 * One Bedrock builder's own hologram settings (HoloPrint track step J). Immutable; every control returns
 * the next view. HEL-BlueprintExt sends it to that player's copy of houseofel:blueprint as entity properties.
 *
 * Layers are counted from the bottom of the tile (layer 0 = the tile origin's Y), like HoloPrint does.
 * Stepping past the top or below layer 0 goes back to showing every layer, the same wrap HoloPrint uses.
 *
 * @param layer   0-based layer, only used when mode isn't ALL
 * @param opacity HoloPrint's 7 opacity steps, 0..6 = 40%..100%
 */
record BlueprintView(int layer, Mode mode, int opacity, boolean visible) {

    static final int MAX_OPACITY = 6;
    static final BlueprintView DEFAULT = new BlueprintView(0, Mode.ALL, 4, true);

    enum Mode {
        /** Every layer. */
        ALL("all"),
        /** Only the chosen layer. */
        SINGLE("single"),
        /** The chosen layer and everything below it. */
        UP_TO("up_to");

        final String json;

        Mode(String json) {
            this.json = json;
        }

        static Mode fromJson(String s) {
            for (Mode m : values()) {
                if (m.json.equals(s)) {
                    return m;
                }
            }
            return ALL;
        }
    }

    /** From "all layers", up starts at the bottom layer and down at the top one, showing only that layer. */
    BlueprintView layerUp(int height) {
        if (mode == Mode.ALL) {
            return withLayer(0, layeredMode());
        }
        int next = clampLayer(height) + 1;
        return next >= height ? withMode(Mode.ALL) : withLayer(next, mode);
    }

    BlueprintView layerDown(int height) {
        if (mode == Mode.ALL) {
            return withLayer(Math.max(0, height - 1), layeredMode());
        }
        int next = clampLayer(height) - 1;
        return next < 0 ? withMode(Mode.ALL) : withLayer(next, mode);
    }

    BlueprintView setLayer(int n, int height) {
        return withLayer(Math.max(0, Math.min(height - 1, n)), mode == Mode.ALL ? Mode.SINGLE : mode);
    }

    BlueprintView showAll() {
        return withMode(Mode.ALL);
    }

    /** SINGLE or UP_TO; keeps the current layer. */
    BlueprintView mode(Mode next) {
        return new BlueprintView(layer, next, opacity, visible);
    }

    BlueprintView opacityUp() {
        return new BlueprintView(layer, mode, Math.min(MAX_OPACITY, opacity + 1), visible);
    }

    BlueprintView opacityDown() {
        return new BlueprintView(layer, mode, Math.max(0, opacity - 1), visible);
    }

    BlueprintView toggle() {
        return new BlueprintView(layer, mode, opacity, !visible);
    }

    int opacityPercent() {
        return 40 + opacity * 10;
    }

    /** The layer as the hologram will show it on a tile this tall. */
    int clampLayer(int height) {
        return Math.max(0, Math.min(height - 1, layer));
    }

    /** "all layers", "layer 5 of 71 (Y 45) only", "layers up to 5 of 71 (Y 45)"; originY = the tile's bottom. */
    String describe(int height, int originY) {
        String what = switch (mode) {
            case ALL -> "all layers";
            case SINGLE -> "layer " + clampLayer(height) + " of " + height + " (Y " + (originY + clampLayer(height)) + ") only";
            case UP_TO -> "layers up to " + clampLayer(height) + " of " + height + " (Y " + (originY + clampLayer(height)) + ")";
        };
        return what + ", opacity " + opacityPercent() + "%" + (visible ? "" : ", hidden");
    }

    private Mode layeredMode() {
        return mode == Mode.ALL ? Mode.SINGLE : mode;
    }

    private BlueprintView withLayer(int l, Mode m) {
        return new BlueprintView(l, m, opacity, visible);
    }

    private BlueprintView withMode(Mode m) {
        return new BlueprintView(layer, m, opacity, visible);
    }
}
