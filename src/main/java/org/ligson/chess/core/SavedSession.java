package org.ligson.chess.core;

import java.util.List;

/**
 * 一份保存的对局进度：棋种 + 难度 + 落子历史（token 重演即可复原）。
 */
public record SavedSession(String gameId, String level, List<String> tokens, long savedAt) {

    public boolean resumable() {
        return tokens != null && !tokens.isEmpty();
    }
}