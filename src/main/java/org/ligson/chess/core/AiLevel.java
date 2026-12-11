package org.ligson.chess.core;

/**
 * AI 难度。
 */
public enum AiLevel {

    BEGINNER("初级"),
    INTERMEDIATE("中级"),
    ADVANCED("高级");

    private final String label;

    AiLevel(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}