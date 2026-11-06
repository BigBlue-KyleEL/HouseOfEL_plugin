package com.houseofel.travel;

import org.bukkit.command.TabExecutor;

import java.lang.reflect.Method;
import java.util.logging.Logger;

/**
 * Talks to HEL-Core's sub-command registry by reflection only, so HEL-Travel runs on any HEL-Core build.
 * Older HEL-Core jars (live, built from 6c5c26d) have no registerSubcommand / unregisterSubcommand; there the
 * calls just report false and the standalone /heltravel command is the way in. Nothing here ever throws.
 * HEL-Travel has no compile-time dependency on HEL-Core at all (a unit test checks the bytecode for that).
 */
final class CoreHook {
    private CoreHook() {}

    /** Calls {@code core.registerSubcommand(name, executor)} if that method exists. */
    static boolean register(Object core, String name, TabExecutor executor, Logger log) {
        return call(core, "registerSubcommand", new Class<?>[]{String.class, TabExecutor.class},
                new Object[]{name, executor}, log);
    }

    /** Calls {@code core.unregisterSubcommand(name)} if that method exists. */
    static boolean unregister(Object core, String name, Logger log) {
        return call(core, "unregisterSubcommand", new Class<?>[]{String.class}, new Object[]{name}, log);
    }

    private static boolean call(Object core, String method, Class<?>[] types, Object[] args, Logger log) {
        if (core == null) return false;
        try {
            Method m = core.getClass().getMethod(method, types);
            m.invoke(core, args);
            return true;
        } catch (NoSuchMethodException e) {
            return false;
        } catch (Throwable t) { // ReflectiveOperationException, RuntimeException, LinkageError: never fail enable
            if (log != null) log.warning("HEL-Core " + method + " failed (" + t + "); /heltravel still works.");
            return false;
        }
    }
}
