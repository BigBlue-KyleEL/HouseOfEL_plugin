package com.houseofel.weapons.engine;

import java.util.Set;

/** Does a joining player need the "get the House of EL client pack" message? (Never kicks.) */
public final class ModCheck {
    public enum Verdict { BEDROCK, HAS_MOD, MISSING }

    private ModCheck() {
    }

    public static Verdict decide(boolean bedrock, Set<String> listeningChannels, String channel) {
        if (bedrock) return Verdict.BEDROCK;
        return listeningChannels != null && listeningChannels.contains(channel) ? Verdict.HAS_MOD : Verdict.MISSING;
    }

    public static String message(String template, String player, String url) {
        String u = url == null || url.isBlank() ? "ask Kyle for it" : url;
        return template.replace("{player}", player).replace("{url}", u);
    }
}
