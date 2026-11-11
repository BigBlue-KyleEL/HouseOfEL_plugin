package com.houseofel.quests.state;

/** Where one player stands on one quest. {@code step} only means something while ACTIVE. */
public record QuestProgress(Status status, int step) {

    public enum Status { NOT_STARTED, ACTIVE, COMPLETED, REWARD_CLAIMED }

    public static final QuestProgress NOT_STARTED = new QuestProgress(Status.NOT_STARTED, 0);

    public static QuestProgress active(int step) {
        return new QuestProgress(Status.ACTIVE, step);
    }

    public static QuestProgress completed() {
        return new QuestProgress(Status.COMPLETED, 0);
    }

    public static QuestProgress claimed() {
        return new QuestProgress(Status.REWARD_CLAIMED, 0);
    }
}
