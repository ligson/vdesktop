package org.ligson.chess.ui;

import org.ligson.chess.mahjong.Tile;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SoundManagerTest {

    @Test
    void everyMahjongRecordingNameMatchesTileSuit() {
        assertEquals("四万", SoundManager.mahjongRecordingName(Tile.parseId("4m")));
        assertEquals("四饼", SoundManager.mahjongRecordingName(Tile.parseId("4p")));
        assertEquals("四条", SoundManager.mahjongRecordingName(Tile.parseId("4s")));
        assertEquals("东风", SoundManager.mahjongRecordingName(Tile.WIND_E));
        assertEquals("北风", SoundManager.mahjongRecordingName(Tile.WIND_N));
        assertEquals("红中", SoundManager.mahjongRecordingName(Tile.DRAGON_Z));
        assertEquals("发财", SoundManager.mahjongRecordingName(Tile.DRAGON_F));
        assertEquals("白板", SoundManager.mahjongRecordingName(Tile.DRAGON_B));
    }
}
