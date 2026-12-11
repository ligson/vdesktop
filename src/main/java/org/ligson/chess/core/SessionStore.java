package org.ligson.chess.core;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;

/**
 * 对局进度存档：每种棋一个槽位（{@code <dir>/<gameId>.session}），
 * 大厅据此显示"继续"。换棋种时询问是否保存，保存的就是这里。
 */
public class SessionStore {

    private static final String KEY_GAME = "game";
    private static final String KEY_LEVEL = "level";
    private static final String KEY_TOKENS = "tokens";
    private static final String KEY_SAVED_AT = "savedAt";

    private final Path dir;

    public SessionStore(Path dir) {
        this.dir = dir;
    }

    public Path dir() {
        return dir;
    }

    private Path file(String gameId) {
        return dir.resolve(gameId + ".session");
    }

    public void save(SavedSession session) {
        Properties props = new Properties();
        props.setProperty(KEY_GAME, session.gameId());
        props.setProperty(KEY_LEVEL, session.level());
        props.setProperty(KEY_TOKENS, String.join(" ", session.tokens()));
        props.setProperty(KEY_SAVED_AT, String.valueOf(session.savedAt()));
        try {
            Files.createDirectories(dir);
            try (OutputStream out = Files.newOutputStream(file(session.gameId()))) {
                props.store(out, "ShouTan session - saved progress");
            }
        } catch (IOException e) {
            // 写不进去就算了，下次再问
        }
    }

    /** 该棋种的存档，无则 empty。 */
    public SavedSession load(String gameId) {
        Path f = file(gameId);
        if (!Files.exists(f)) {
            return null;
        }
        Properties props = new Properties();
        try (InputStream in = Files.newInputStream(f)) {
            props.load(in);
        } catch (IOException e) {
            return null;
        }
        String tokens = props.getProperty(KEY_TOKENS, "");
        List<String> list = tokens.isEmpty() ? List.of() : Arrays.asList(tokens.split(" "));
        long savedAt = Long.parseLong(props.getProperty(KEY_SAVED_AT, "0"));
        return new SavedSession(props.getProperty(KEY_GAME, gameId),
                props.getProperty(KEY_LEVEL, "BEGINNER"), list, savedAt);
    }

    public void delete(String gameId) {
        try {
            Files.deleteIfExists(file(gameId));
        } catch (IOException e) {
            // 删不掉就算了
        }
    }
}