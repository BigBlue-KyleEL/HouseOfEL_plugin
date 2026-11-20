package com.houseofel.builder.npc.summon;

import java.text.Normalizer;
import java.util.Locale;
import java.util.UUID;

/**
 * Matching for "&lt;Name&gt;, prithee come hither." — pure string logic, no Bukkit, so it is
 * unit-tested directly. Both the message and the expected "name + phrase" are reduced the
 * same way (lower-case, punctuation to spaces, runs of spaces collapsed) and must then be
 * exactly equal: "Walter, prithee, come hither!" matches, "Good Walter, prithee come
 * hither" does not, because nothing may come before the name or after the phrase.
 */
public final class SummonPhrase {

    /** One Helper the speaker might be addressing: its handle, base name, and recorded owner (null = none recorded). */
    public record Candidate<T>(T handle, String baseName, UUID owner) { }

    private SummonPhrase() { }

    /** Lower-case, every non letter/digit becomes a space, spaces collapsed and trimmed. */
    public static String normalize(String text) {
        if (text == null) return "";
        String nfc = Normalizer.normalize(text, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
        return nfc.replaceAll("[^\\p{L}\\p{M}\\p{N}]+", " ").trim();
    }

    /** Cheap first filter (safe off the main thread): does the message end in the configured phrase at all? */
    public static boolean endsWithPhrase(String message, String phrase) {
        String m = normalize(message);
        String p = normalize(phrase);
        return !p.isEmpty() && m.endsWith(" " + p);
    }

    /** True when the whole message is exactly the name followed by the phrase. */
    public static boolean matches(String message, String baseName, String phrase) {
        String p = normalize(phrase);
        String n = normalize(baseName);
        if (p.isEmpty() || n.isEmpty()) return false;
        return normalize(message).equals(n + " " + p);
    }

    /**
     * Same rule as the rest of the builder's owner checks: a Helper with a recorded owner
     * answers only that player; one with no owner on record (made before the Death Policy
     * and never dispatched since) answers anyone.
     */
    public static boolean mayCommand(UUID owner, UUID speaker) {
        return owner == null || owner.equals(speaker);
    }

    /** The speaker's own Helper named in this message, or null (wrong name, someone else's Helper, no match). */
    public static <T> T findTarget(String message, String phrase, UUID speaker, Iterable<Candidate<T>> candidates) {
        for (Candidate<T> c : candidates) {
            if (matches(message, c.baseName(), phrase) && mayCommand(c.owner(), speaker)) {
                return c.handle();
            }
        }
        return null;
    }
}
