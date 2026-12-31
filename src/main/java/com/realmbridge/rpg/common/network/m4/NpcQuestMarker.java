package com.realmbridge.rpg.common.network.m4;

/**
 * Overhead quest status marker rendered above {@code RpgNpcEntity}.
 * Priority order (highest first): TURN_IN_READY > AVAILABLE_MAIN > AVAILABLE_SIDE > IN_PROGRESS > NONE.
 */
public enum NpcQuestMarker {
    NONE(0, "", 0xFFFFFFFF),
    IN_PROGRESS(1, "?", 0xFFB8C4D4),
    AVAILABLE_SIDE(2, "!", 0xFF4FC3F7),
    AVAILABLE_MAIN(3, "!", 0xFFFFD54F),
    TURN_IN_READY(4, "?", 0xFFFFD54F);

    private final int priority;
    private final String symbol;
    private final int argbColor;

    NpcQuestMarker(int priority, String symbol, int argbColor) {
        this.priority = priority;
        this.symbol = symbol;
        this.argbColor = argbColor;
    }

    public int priority() {
        return this.priority;
    }

    public String symbol() {
        return this.symbol;
    }

    public int argbColor() {
        return this.argbColor;
    }

    public NpcQuestMarker maxPriority(NpcQuestMarker other) {
        if (other == null) {
            return this;
        }
        return other.priority > this.priority ? other : this;
    }

    public static NpcQuestMarker fromOrdinal(int ord) {
        NpcQuestMarker[] values = values();
        return (ord >= 0 && ord < values.length) ? values[ord] : NONE;
    }
}
