package org.ligson.chess.ai;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.ligson.chess.model.Board;
import org.ligson.chess.model.Stone;
import org.ligson.chess.model.StoneColor;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ProfileTest {

    @Test
    void recordsZoneAndAxis(@TempDir Path dir) {
        Profile p = new Profile(dir.resolve("profile.properties"));
        Board board = new Board();
        board.place(StoneColor.BLACK, 9, 9);
        board.place(StoneColor.BLACK, 9, 10);
        p.recordHumanMove(board, new Stone(StoneColor.BLACK, 9, 11)); // 横向三连

        assertEquals(1, p.zoneCount(p.zone(9, 11)));
        assertEquals(1, p.axisCount(0)); // HORIZONTAL
        assertEquals(0, p.humanMoveCount() - 1); // 只有这一手被记录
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
        Stone first = new Stone(StoneColor.BLACK, 9, 9);
        Stone reply = new Stone(StoneColor.WHITE, 10, 10);
        p.recordOpening(first, reply);
        assertNull(p.bookReply(first), "只出现 1 次不入库");
        p.recordOpening(first, reply);
        Stone book = p.bookReply(first);
        assertNotNull(book);
        assertEquals(10, book.row());
        assertEquals(10, book.col());
        assertNull(p.bookReply(new Stone(StoneColor.BLACK, 5, 5)), "别的开局不串");
    }

    @Test
    void saveLoadRoundTrip(@TempDir Path dir) {
        Path file = dir.resolve("profile.properties");
        Profile p = new Profile(file);
        Board board = new Board();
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
    void zoneAffinitySkewsTowardFrequentZone(@TempDir Path dir) {
        Profile p = new Profile(dir.resolve("profile.properties"));
        Board board = new Board();
        // 全下在左上角
        for (int i = 0; i < 5; i++) {
            Stone s = new Stone(StoneColor.BLACK, 1, 1);
            board.place(StoneColor.BLACK, 1, 1 + i);
            p.recordHumanMove(board, s);
        }
        assertTrue(p.zoneAffinity(0) > 0.9, "左上区亲和度应接近 1");
        assertEquals(0, p.zoneAffinity(8));
        assertTrue(p.zoneBonus(1, 1) > p.zoneBonus(17, 17));
    }
}