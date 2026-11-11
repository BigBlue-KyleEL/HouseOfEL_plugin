package com.houseofel.quests.model;

/** A quest file that can't be used. The message names the file and the exact problem. */
public final class QuestLoadException extends Exception {
    public QuestLoadException(String message) {
        super(message);
    }
}
