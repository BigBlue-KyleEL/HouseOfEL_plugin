package com.houseofel.builder.pathfinder;

import java.util.List;

/** Road widths the wizard offers — odd so the road has a true centre column. */
public final class PathWidths {

    public static final List<Integer> OPTIONS = List.of(1, 3, 5, 7);

    private PathWidths() {}

    public static boolean isValid(int width) {
        return OPTIONS.contains(width);
    }

    /** Columns either side of the centre line: 0 for a 1-wide trail, 3 for a 7-wide road. */
    public static int halfWidth(int width) {
        return width / 2;
    }

    public static String label(int width) {
        return width + (width == 1 ? " block" : " blocks");
    }

    /** Parses a wizard action like {@code "width_5"}; null for anything else. */
    public static Integer fromAction(String action) {
        if (action == null || !action.startsWith("width_")) return null;
        try {
            int width = Integer.parseInt(action.substring("width_".length()));
            return isValid(width) ? width : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
