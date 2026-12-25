package com.houseofel.weapons.engine;

import java.io.BufferedReader;
import java.io.Reader;
import java.util.HashMap;
import java.util.Map;

/**
 * Where the lantern of the Sunset Bubbler is in every tick of every clip (nara_rings.txt, written with the packs by
 * tools/weapons/narashi_v2/clips.py): pixels from her feet, x to her right, y up, z behind her.
 */
public final class StaffRings {
    private final Map<String, int[][]> clips = new HashMap<>();

    public StaffRings(Reader in) {
        new BufferedReader(in).lines().map(String::trim).filter(l -> !l.isEmpty()).forEach(l -> {
            String[] w = l.split(" ");
            int[][] p = new int[w.length - 1][3];
            for (int i = 1; i < w.length; i++) {
                String[] c = w[i].split(",");
                for (int k = 0; k < 3; k++) p[i - 1][k] = Integer.parseInt(c[k]);
            }
            clips.put(w[0], p);
        });
    }

    /** {x, y, z}; a clip nobody knows is "ready", a tick past its end its last one. */
    public int[] at(String clip, int tick) {
        int[][] p = clips.getOrDefault(clip, clips.get("ready"));
        return p[Math.clamp(tick, 0, p.length - 1)];
    }

    public int count() {
        return clips.size();
    }
}
