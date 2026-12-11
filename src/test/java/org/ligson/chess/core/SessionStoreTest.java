package org.ligson.chess.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SessionStoreTest {

    @Test
    void saveLoadRoundTrip(@TempDir Path dir) {
        SessionStore store = new SessionStore(dir);
        SavedSession s = new SavedSession("gomoku", "ADVANCED", List.of("7.7", "7.8", "8.8"), 123L);
        store.save(s);

        SavedSession loaded = store.load("gomoku");
        assertNotNull(loaded);
        assertEquals("gomoku", loaded.gameId());
        assertEquals("ADVANCED", loaded.level());
        assertEquals(List.of("7.7", "7.8", "8.8"), loaded.tokens());
        assertEquals(123L, loaded.savedAt());
        assertTrue(loaded.resumable());
    }

    @Test
    void loadMissingIsNull(@TempDir Path dir) {
        assertNull(new SessionStore(dir).load("go"));
    }

    @Test
    void deleteRemovesSession(@TempDir Path dir) {
        SessionStore store = new SessionStore(dir);
        store.save(new SavedSession("go", "BEGINNER", List.of("9.9"), 1L));
        assertNotNull(store.load("go"));
        store.delete("go");
        assertNull(store.load("go"));
        // 删不存在的也不炸
        store.delete("go");
    }

    @Test
    void twoGamesDoNotCollide(@TempDir Path dir) {
        SessionStore store = new SessionStore(dir);
        store.save(new SavedSession("gomoku", "BEGINNER", List.of("7.7"), 1L));
        store.save(new SavedSession("go", "INTERMEDIATE", List.of("9.9", "P"), 2L));
        assertEquals(List.of("7.7"), store.load("gomoku").tokens());
        assertEquals(List.of("9.9", "P"), store.load("go").tokens());
        store.delete("gomoku");
        assertNull(store.load("gomoku"));
        assertNotNull(store.load("go"));
    }

    @Test
    void emptyTokensNotResumable() {
        assertFalse(new SavedSession("go", "BEGINNER", List.of(), 1L).resumable());
        assertFalse(new SavedSession("go", "BEGINNER", null, 1L).resumable());
        assertTrue(new SavedSession("go", "BEGINNER", List.of("9.9"), 1L).resumable());
    }
}