package com.houseofel.weapons.engine;

import java.util.Optional;
import java.util.UUID;

/**
 * The holder's bound Pact ally, saved as a UUID string in the holder's own data (the player's PersistentDataContainer,
 * key {@code hel_weapons:pact_ally}), so it survives relogs and restarts. An offline or out-of-range ally keeps the
 * bind; it just does nothing until they are back.
 */
public final class PactBinding {
    /** Where the string lives (the holder's PDC in game, a map in tests). */
    public interface Store {
        String get();

        void set(String value);

        void remove();
    }

    private PactBinding() {
    }

    public static Optional<UUID> read(Store store) {
        String raw = store.get();
        if (raw == null || raw.isBlank()) return Optional.empty();
        try {
            return Optional.of(UUID.fromString(raw.trim()));
        } catch (IllegalArgumentException e) {   // a damaged value means "no ally", never an error
            return Optional.empty();
        }
    }

    /** Binds {@code ally}; null (or the holder herself) removes the bind. @return the ally now bound, if any */
    public static Optional<UUID> write(Store store, UUID holder, UUID ally) {
        if (ally == null || ally.equals(holder)) {
            store.remove();
            return Optional.empty();
        }
        store.set(ally.toString());
        return Optional.of(ally);
    }
}
