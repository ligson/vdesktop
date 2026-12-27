package org.ligson.chess.ui;

import org.ligson.chess.mahjong.Tile;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.Clip;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.FloatControl;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Small, optional sound layer. Missing audio devices or files never affect a game. */
public final class SoundManager {

    private static final int SAMPLE_RATE = 22_050;
    private static final AudioFormat FORMAT = new AudioFormat(SAMPLE_RATE, 16, 1, true, false);
    private static final Map<String, byte[]> CACHE = new ConcurrentHashMap<>();
    private static Clip background;
    private static Clip voice;
    private static String backgroundGame;
    private static volatile boolean muted;
    /** Background music is off by default because users often prefer a quiet table. */
    private static volatile boolean musicMuted = true;
    private static volatile BackgroundStyle backgroundStyle = BackgroundStyle.CALM;
    /** Playback rate shared by voice and effects. 1.5x/2x shortens clips too. */
    private static volatile double playbackSpeed = 1.0;

    private SoundManager() {
    }

    public enum Effect {
        PLACE, CAPTURE, CHECK, WIN, PASS, DRAW, DISCARD, PON, KONG, HU
    }

    public enum BackgroundStyle {
        CALM("柔和"), CLASSIC("古典"), CUSTOM("自定义录音");

        private final String label;

        BackgroundStyle(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    public static void startBackground(String gameId) {
        if (!enabled() || !musicEnabled() || gameId.equals(backgroundGame)) {
            return;
        }
        stopBackground();
        try {
            String resource = backgroundStyle == BackgroundStyle.CUSTOM
                    ? "/audio/" + gameId + "/background-custom.wav"
                    : "/audio/" + gameId + "/background.wav";
            Clip clip = loadClip(resource);
            if (clip == null) {
                clip = AudioSystem.getClip();
                byte[] fallback = backgroundBytes(gameId, backgroundStyle);
                clip.open(FORMAT, fallback, 0, fallback.length);
            }
            clip.loop(Clip.LOOP_CONTINUOUSLY);
            clip.start();
            background = clip;
            backgroundGame = gameId;
        } catch (Exception ignored) {
            background = null;
            backgroundGame = null;
        }
    }

    public static void stopBackground() {
        if (background != null) {
            background.stop();
            background.close();
            background = null;
        }
        backgroundGame = null;
    }

    public static boolean isMuted() {
        return muted;
    }

    public static boolean isMusicMuted() {
        return musicMuted;
    }

    public static void setMuted(boolean value) {
        muted = value;
        if (value) {
            stopBackground();
        }
    }

    public static void setMusicMuted(boolean value) {
        musicMuted = value;
        if (value) {
            stopBackground();
        }
    }

    public static BackgroundStyle backgroundStyle() {
        return backgroundStyle;
    }

    public static void setBackgroundStyle(BackgroundStyle style) {
        backgroundStyle = style == null ? BackgroundStyle.CALM : style;
        musicMuted = false;
        stopBackground();
    }

    public static double playbackSpeed() {
        return playbackSpeed;
    }

    public static void setPlaybackSpeed(double speed) {
        double next = speed <= 1.0 ? 1.0 : speed <= 1.5 ? 1.5 : 2.0;
        playbackSpeed = next;
        applyPlaybackSpeed(background);
        applyPlaybackSpeed(voice);
    }

    public static void play(String gameId, Effect effect) {
        if (!enabled()) {
            return;
        }
        playClip("/audio/" + gameId + "/" + effect.name().toLowerCase() + ".wav",
                effectBytes(gameId, effect));
    }

    /** Plays a custom recording for a tile when present, otherwise a distinct tile cue. */
    public static void playMahjongTile(int tileId, boolean discard) {
        if (!enabled()) {
            return;
        }
        String token = Tile.of(tileId).token();
        String name = discard ? "discard-" + token : "tile-" + token;
        if (discard) {
            playVoice("/audio/mahjong/" + name + ".wav", tileBytes(tileId, true));
        } else {
            playClip("/audio/mahjong/" + name + ".wav", tileBytes(tileId, false));
        }
    }

    /** Plays the bundled Chinese name recording of a discarded tile. */
    public static void speakMahjongTile(int tileId) {
        if (!enabled()) {
            return;
        }
        String token = Tile.of(tileId).token();
        playVoice("/audio/mahjong/discard-" + token + ".wav", tileBytes(tileId, true));
    }

    /** Stable token-to-spoken-name mapping used by the bundled recordings. */
    static String mahjongRecordingName(int tileId) {
        Tile tile = Tile.of(tileId);
        if (tile.isNumber()) {
            String[] numbers = {"一", "二", "三", "四", "五", "六", "七", "八", "九"};
            String suit = switch (tile.suit()) {
                case M -> "万";
                case P -> "饼";
                case S -> "条";
                default -> "牌";
            };
            return numbers[tile.rank() - 1] + suit;
        }
        return switch (tileId) {
            case Tile.WIND_E -> "东风";
            case Tile.WIND_S -> "南风";
            case Tile.WIND_W -> "西风";
            case Tile.WIND_N -> "北风";
            case Tile.DRAGON_Z -> "红中";
            case Tile.DRAGON_F -> "发财";
            case Tile.DRAGON_B -> "白板";
            default -> "麻将牌";
        };
    }

    private static synchronized void playVoice(String resource, byte[] fallback) {
        try {
            if (voice != null) {
                voice.stop();
                voice.close();
            }
            Clip next = loadClip(resource);
            if (next == null) {
                next = AudioSystem.getClip();
                next.open(FORMAT, fallback, 0, fallback.length);
            }
            voice = next;
            applyPlaybackSpeed(next);
            Clip active = next;
            active.addLineListener(e -> {
                if (e.getType() == javax.sound.sampled.LineEvent.Type.STOP) {
                    synchronized (SoundManager.class) {
                        if (voice == active) {
                            voice = null;
                        }
                    }
                    active.close();
                }
            });
            active.start();
        } catch (Exception ignored) {
            voice = null;
        }
    }

    private static boolean enabled() {
        return !muted && !Boolean.getBoolean("shoutan.sound.muted");
    }

    private static boolean musicEnabled() {
        return !musicMuted && !Boolean.getBoolean("shoutan.sound.music.muted");
    }

    private static void playClip(String resource, byte[] fallback) {
        try {
            Clip clip = loadClip(resource);
            if (clip == null) {
                clip = AudioSystem.getClip();
                clip.open(FORMAT, fallback, 0, fallback.length);
            }
            applyPlaybackSpeed(clip);
            Clip active = clip;
            active.addLineListener(e -> {
                if (e.getType() == javax.sound.sampled.LineEvent.Type.STOP) {
                    active.close();
                }
            });
            active.start();
        } catch (Exception ignored) {
            // Sound is an enhancement. Headless tests and machines without audio stay playable.
        }
    }

    private static Clip loadClip(String resource) {
        try (InputStream in = SoundManager.class.getResourceAsStream(resource)) {
            if (in == null) {
                return null;
            }
            try (AudioInputStream stream = AudioSystem.getAudioInputStream(in)) {
                Clip clip = AudioSystem.getClip();
                clip.open(stream);
                return clip;
            }
        } catch (Exception ignored) {
            return null;
        }
    }

    private static void applyPlaybackSpeed(Clip clip) {
        if (clip == null || playbackSpeed == 1.0) return;
        try {
            FloatControl rate = (FloatControl) clip.getControl(FloatControl.Type.SAMPLE_RATE);
            float target = (float) (clip.getFormat().getSampleRate() * playbackSpeed);
            rate.setValue(Math.max(rate.getMinimum(), Math.min(rate.getMaximum(), target)));
        } catch (IllegalArgumentException | IllegalStateException ignored) {
            // Some audio devices do not expose SAMPLE_RATE. The game remains playable.
        }
    }

    private static byte[] effectBytes(String gameId, Effect effect) {
        int base = switch (effect) {
            case PLACE -> gameId.equals("xiangqi") ? 180 : 240;
            case CAPTURE -> 130;
            case CHECK -> 520;
            case WIN -> 660;
            case PASS -> 320;
            case DRAW -> gameId.equals("mahjong") ? 210 : 270;
            case DISCARD -> 150;
            case PON -> 390;
            case KONG -> 460;
            case HU -> 760;
        };
        return tone(base, effect == Effect.WIN || effect == Effect.HU ? 260 : 95,
                effect == Effect.CAPTURE ? 0.9 : 0.55);
    }

    private static byte[] tileBytes(int tileId, boolean discard) {
        int frequency = 180 + (tileId % 17) * 24;
        byte[] first = tone(frequency, discard ? 70 : 105, 0.48);
        if (!discard) {
            byte[] second = tone(frequency * 2, 55, 0.30);
            byte[] combined = new byte[first.length + second.length];
            System.arraycopy(first, 0, combined, 0, first.length);
            System.arraycopy(second, 0, combined, first.length, second.length);
            return combined;
        }
        return first;
    }

    private static byte[] backgroundBytes(String gameId, BackgroundStyle style) {
        String key = "bg:" + gameId + ":" + style;
        return CACHE.computeIfAbsent(key, k -> {
            int[] calm = gameId.equals("go") ? new int[]{196, 247, 294, 247}
                    : gameId.equals("xiangqi") ? new int[]{147, 185, 220, 185}
                    : gameId.equals("mahjong") ? new int[]{220, 262, 330, 262, 196, 247}
                    : new int[]{196, 247, 294, 392};
            int[] classic = gameId.equals("mahjong") ? new int[]{165, 196, 220, 247, 220, 196}
                    : new int[]{174, 220, 262, 220, 196, 247};
            int[] notes = style == BackgroundStyle.CLASSIC ? classic : calm;
            int noteMs = style == BackgroundStyle.CLASSIC ? 520 : (gameId.equals("mahjong") ? 360 : 460);
            byte[] out = new byte[0];
            for (int note : notes) {
                byte[] part = tone(note, noteMs, 0.075);
                byte[] next = new byte[out.length + part.length];
                System.arraycopy(out, 0, next, 0, out.length);
                System.arraycopy(part, 0, next, out.length, part.length);
                out = next;
            }
            return out;
        });
    }

    private static byte[] tone(int frequency, int milliseconds, double volume) {
        int samples = Math.max(1, SAMPLE_RATE * milliseconds / 1000);
        byte[] out = new byte[samples * 2];
        for (int i = 0; i < samples; i++) {
            double t = i / (double) SAMPLE_RATE;
            double envelope = Math.min(1, i / 220.0)
                    * Math.min(1, (samples - i) / 900.0);
            short value = (short) (Math.sin(2 * Math.PI * frequency * t)
                    * 32767 * volume * envelope);
            out[i * 2] = (byte) (value & 0xff);
            out[i * 2 + 1] = (byte) (value >>> 8);
        }
        return out;
    }
}
