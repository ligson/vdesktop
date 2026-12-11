package org.ligson.chess.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.ligson.chess.gomoku.GomokuEngine;
import org.ligson.chess.model.Stone;
import org.ligson.chess.model.StoneColor;

import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ProfileTest {

    @Test
    void recordsZoneAndAxis(@TempDir Path dir) {
        Profile p = new Profile(dir.resolve("profile.properties"));
        GomokuEngine board = new GomokuEngine();
        board.place(StoneColor.BLACK, 9, 9);
        board.place(StoneColor.BLACK, 9, 10);
        p.recordHumanMove(board, new Stone(StoneColor.BLACK, 9, 11)); // 横向三连

        assertEquals(1, p.zoneCount(p.zone(15, 9, 11)));
        assertEquals(1, p.axisCount(0)); // HORIZONTAL
        assertEquals(1, p.humanMoveCount()); // 只有这一手被记录
    }

    @Test
    void zoneScalesWithBoardSize(@TempDir Path dir) {
        Profile p = new Profile(dir.resolve("profile.properties"));
        // 天元在两种棋盘上都居中（3x3 的中心区）
        assertEquals(4, p.zone(15, 7, 7));
        assertEquals(4, p.zone(19, 9, 9));
        assertEquals(0, p.zone(15, 0, 0));
        assertEquals(8, p.zone(15, 14, 14));
    }

    @Test
    void winRateAndDefenseWeight(@TempDir Path dir) {
        Profile p = new Profile(dir.resolve("profile.properties"));
        assertEquals(0.5, p.humanWinRate());
        p.recordResult(StoneColor.BLACK);
        p.recordResult(StoneColor.WHITE);
        assertEquals(0.5, p.humanWinRate());
        p.recordResult(StoneColor.BLACK);
        assertEquals(2 / 3.0, p.humanWinRate(), 1e-9);
        // 0.6 + 0.5 * 2/3 = 0.9333
        assertEquals(0.9333, p.defenseWeight(), 1e-3);
    }

    @Test
    void bookNeedsTwoOccurrences(@TempDir Path dir) {
        Profile p = new Profile(dir.resolve("profile.properties"));
        Stone first = new Stone(StoneColor.BLACK, 7, 7);
        Stone reply = new Stone(StoneColor.WHITE, 8, 8);
        p.recordOpening(first, reply);
        assertNull(p.bookReply(first), "只出现 1 次不入库");
        p.recordOpening(first, reply);
        Stone book = p.bookReply(first);
        assertNotNull(book);
        assertEquals(8, book.row());
        assertEquals(8, book.col());
        assertNull(p.bookReply(new Stone(StoneColor.BLACK, 5, 5)), "别的开局不串");
    }

    @Test
    void saveLoadRoundTrip(@TempDir Path dir) {
        Path file = dir.resolve("profile.properties");
        Profile p = new Profile(file);
        GomokuEngine board = new GomokuEngine();
        board.place(StoneColor.BLACK, 3, 3);
        p.recordHumanMove(board, new Stone(StoneColor.BLACK, 3, 3));
        p.recordResult(StoneColor.BLACK);
        p.save();

        Profile reloaded = new Profile(file);
        assertEquals(1, reloaded.games());
        assertEquals(1, reloaded.humanWins());
        assertEquals(1, reloaded.humanMoveCount());
    }

    @Test
    void legacyFileIsMigrated(@TempDir Path dir) {
        // 老档案路径存在、新档案不存在 -> 回退读老档案
        Path legacy = dir.resolve("legacy.properties");
        try (Writer w = Files.newBufferedWriter(legacy)) {
            w.write("games=3\nhumanWins=1\n");
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        Profile p = new Profile(dir.resolve("new.properties"), legacy);
        assertEquals(3, p.games());
        assertEquals(1, p.humanWins());
    }

    @Test
    void zoneAffinitySkewsTowardFrequentZone(@TempDir Path dir) {
        Profile p = new Profile(dir.resolve("profile.properties"));
        GomokuEngine board = new GomokuEngine();
        // 全下在左上角（15 路下 (1,1)..(1,4) 都在第 0 区）
        for (int i = 1; i <= 4; i++) {
            Stone s = new Stone(StoneColor.BLACK, 1, i);
            board.place(StoneColor.BLACK, 1, i);
            p.recordHumanMove(board, s);
        }
        assertTrue(p.zoneAffinity(15, 0) > 0.9, "左上区亲和度应接近 1");
        assertEquals(0, p.zoneAffinity(15, 8));
        assertTrue(p.zoneBonus(15, 1, 1) > p.zoneBonus(15, 13, 13));
    }

    @Test
    void recordZoneWorksForAnyGame(@TempDir Path dir) {
        // 围棋只用 recordZone：区域计数不依赖五子棋引擎
        Profile p = new Profile(dir.resolve("profile.properties"));
        p.recordZone(19, new Stone(StoneColor.BLACK, 3, 3));
        assertEquals(1, p.zoneCount(p.zone(19, 3, 3)));
        assertEquals(1, p.humanMoveCount());
    }
}