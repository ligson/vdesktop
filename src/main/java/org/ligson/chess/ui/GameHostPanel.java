package org.ligson.chess.ui;

import org.ligson.chess.core.Ai;
import org.ligson.chess.core.AiLevel;
import org.ligson.chess.core.Game;
import org.ligson.chess.core.GameEngine;
import org.ligson.chess.core.Profile;
import org.ligson.chess.core.SavedSession;
import org.ligson.chess.core.SessionStore;
import org.ligson.chess.model.StoneColor;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;

/**
 * 对局宿主：一种棋一个子类面板（{@code GomokuPanel} / {@code GoPanel}），
 * 通用部分全在这里——
 *
 * - 阶段机：CHOOSING（选难度覆盖层）-> PLAYING -> 终局覆盖层（再来一局/换难度）；
 * - 会话存档：右上角"回大厅"按钮或 F3 离开，对局未完先问 SavePrompt，
 *   选保存就写 {@link SessionStore}，大厅里"继续"可恢复原进度接着玩；
 * - 悔棋（F2，退回该人类走）、快捷键 R/Enter/F1/F3/P。
 *
 * 棋种差异由子类钩子提供：落子点击、pass、额外绘制（连线/最后一手标记）、状态文案。
 */
public abstract class GameHostPanel extends BoardPanel {

    public enum Phase { CHOOSING, PLAYING }

    /** 各棋种都是人类执黑先行（中国象棋把 BLACK 映射成红方）。 */
    protected static final StoneColor HUMAN = StoneColor.BLACK;
    protected static final StoneColor AI_COLOR = StoneColor.WHITE;

    protected final Profile profile;
    protected final SessionStore store;
    private final App app;

    private GameEngine engine;
    protected Ai ai;
    private AiLevel level;
    private Phase phase = Phase.CHOOSING;
    protected boolean gameOver;
    protected String notice;
    protected int hover = -1;
    private boolean lobbyHot;
    /** 磁盘上的存档是否就是当前进度（避免离开时重复问）。 */
    private boolean savedThisGame;

    private final Rectangle[] levelButtons = new Rectangle[3];
    private final Rectangle[] overButtons = new Rectangle[2];
    private final Rectangle lobbyBtn = lobbyButtonRect();

    protected GameHostPanel(Game game, Profile profile, SessionStore store, App app) {
        super(game);
        this.profile = profile;
        this.store = store;
        this.app = app;
        this.engine = game.newEngine();

        int startX = (boardW() - BUTTON_W) / 2;
        int startY = (boardH() - (3 * BUTTON_H + 2 * BUTTON_GAP)) / 2;
        for (int i = 0; i < levelButtons.length; i++) {
            levelButtons[i] = new Rectangle(startX, startY + i * (BUTTON_H + BUTTON_GAP), BUTTON_W, BUTTON_H);
        }
        Rectangle card = cardRect();
        for (int i = 0; i < overButtons.length; i++) {
            overButtons[i] = new Rectangle(card.x + CARD_INSET,
                    card.y + CARD_BTN_Y + i * CARD_BTN_GAP,
                    card.width - 2 * CARD_INSET, BUTTON_H - 4);
        }

        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseReleased(MouseEvent e) {
                if (e.getButton() != MouseEvent.BUTTON1) {
                    return;
                }
                int[] p = toBoard(e.getX(), e.getY());   // 组件坐标 -> 棋盘设计坐标
                if (lobbyBtn.contains(p[0], p[1])) {
                    leaveToLobby();
                } else if (phase == Phase.CHOOSING) {
                    if (!onChooserClick(p[0], p[1])) {
                        onLevelClick(p[0], p[1]);
                    }
                } else if (gameOver) {
                    onOverClick(p[0], p[1]);
                } else {
                    onPlayClick(p[0], p[1]);
                }
            }
        });
        addMouseMotionListener(new MouseMotionAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                int[] p = toBoard(e.getX(), e.getY());
                updateHover(p[0], p[1]);
            }
        });
        addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                switch (e.getKeyCode()) {
                    case KeyEvent.VK_F1 -> {
                        if (phase == Phase.PLAYING) {
                            backToChooser();
                        }
                    }
                    case KeyEvent.VK_F2 -> undo();
                    case KeyEvent.VK_F3 -> leaveToLobby();
                    case KeyEvent.VK_R, KeyEvent.VK_ENTER -> {   // 小键盘 Enter 同报 VK_ENTER
                        if (gameOver) {
                            startGame(level);   // 终局后 R/Enter 同难度再来
                        }
                    }
                    case KeyEvent.VK_P -> {
                        if (supportsPass()) {
                            doPass();
                        }
                    }
                }
            }
        });
    }

    // ------------------------------------------------------------------
    // 访问器（测试/大厅用）
    // ------------------------------------------------------------------

    Phase phase() {
        return phase;
    }

    boolean gameOver() {
        return gameOver;
    }

    AiLevel currentLevel() {
        return level;
    }

    GameEngine engine() {
        return engine;
    }

    /** 磁盘上的会话存档，无则 null。 */
    SavedSession session() {
        return store.load(game().id());
    }

    // ------------------------------------------------------------------
    // 流程
    // ------------------------------------------------------------------

    protected void startGame(AiLevel newLevel) {
        SoundManager.startBackground(game().id());
        level = newLevel;
        ai = game().newAi(newLevel, profile);
        engine = createEngine();
        resetState();
        store.delete(game().id());   // 新开局作废旧存档
        savedThisGame = false;
        phase = Phase.PLAYING;
        repaint();
        requestFocusInWindow();
    }

    /** 大厅"继续"：从存档重演进度接着玩。 */
    void resume(SavedSession session) {
        SoundManager.startBackground(game().id());
        level = AiLevel.valueOf(session.level());
        ai = game().newAi(level, profile);
        engine = createEngine();
        engine.restore(session.tokens());
        gameOver = engine.isOver();
        notice = "已恢复上次进度";
        savedThisGame = false;
        phase = Phase.PLAYING;
        onGameReset();
        repaint();
        requestFocusInWindow();
    }

    protected void backToChooser() {
        phase = Phase.CHOOSING;
        engine = createEngine();
        resetState();
        repaint();
        requestFocusInWindow();
    }

    /** App 进棋种的入口：有可恢复的存档就续玩，否则进选择层。 */
    void enterGame(SavedSession session) {
        if (session != null && session.resumable()) {
            resume(session);
        } else {
            backToChooser();
        }
    }

    protected void saveSession() {
        store.save(new SavedSession(game().id(), level.name(),
                engine.historyTokens(), System.currentTimeMillis()));
        savedThisGame = true;
        notice("进度已保存");
        repaint();
    }

    /** 回大厅（F3 / 右上角按钮）：对局中先问保存，再切卡。 */
    void leaveToLobby() {
        if (phase == Phase.PLAYING && !gameOver && engine.moveCount() > 0 && !savedThisGame) {
            SavePrompt.Choice choice = app.askLeave(this);
            if (choice == SavePrompt.Choice.STAY) {
                return;
            }
            if (choice == SavePrompt.Choice.SAVE) {
                saveSession();
            } else {
                store.delete(game().id());
            }
        }
        SoundManager.stopBackground();
        app.toLobby();
    }

    /** 悔棋：回退到"该人类走"的状态（最多退两手：电脑一手 + 人类一手）。 */
    protected void undo() {
        if (phase != Phase.PLAYING || engine.moveCount() == 0) {
            return;
        }
        engine.undoStep();
        while (engine.moveCount() > 0 && engine.currentTurn() != HUMAN) {
            engine.undoStep();
        }
        gameOver = false;
        notice = null;
        onGameReset();
        repaint();
        requestFocusInWindow();
    }

    private void resetState() {
        gameOver = false;
        notice = null;
        onGameReset();
    }

    protected void notice(String msg) {
        notice = msg;
        repaint();
    }

    /** 钩子：重置/悔棋后清棋种私有状态（五子棋的连线、围棋的标记等）。 */
    protected void onGameReset() {
    }

    protected GameEngine createEngine() {
        return game().newEngine();
    }

    /** Optional controls below the shared difficulty buttons. */
    protected boolean onChooserClick(int x, int y) {
        return false;
    }

    protected void setPlaySpeed(double speed) {
    }

    /** 钩子：本棋种是否支持 pass（围棋 true）。 */
    protected boolean supportsPass() {
        return false;
    }

    /** 钩子：P 键 pass。 */
    protected void doPass() {
    }

    /** 钩子：对局中（非覆盖层）的一次棋盘点击。 */
    protected abstract void onPlayClick(int x, int y);

    // ------------------------------------------------------------------
    // 点击路由
    // ------------------------------------------------------------------

    private void onLevelClick(int x, int y) {
        int i = hoverIndex(levelButtons, x, y);
        if (i >= 0) {
            startGame(AiLevel.values()[i]);
        }
    }

    private void onOverClick(int x, int y) {
        if (overButtons[0].contains(x, y)) {
            startGame(level);          // 再来一局：同难度重开
        } else if (overButtons[1].contains(x, y)) {
            backToChooser();           // 换难度
        }
    }

    private void updateHover(int x, int y) {
        Rectangle[] set = phase == Phase.CHOOSING ? levelButtons : overButtons;
        int h = phase == Phase.CHOOSING || gameOver ? hoverIndex(set, x, y) : -1;
        boolean hot = lobbyBtn.contains(x, y);
        if (h != hover || hot != lobbyHot) {
            hover = h;
            lobbyHot = hot;
            repaint();
        }
    }

    // ------------------------------------------------------------------
    // 绘制
    // ------------------------------------------------------------------

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D raw = (Graphics2D) g.create();
        raw.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        paintBackground(raw);                       // 木纹按组件坐标铺满整窗

        Graphics2D g2 = boardGraphics(g);           // 以下全部棋盘设计坐标，窗口多大铺多大
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        paintBoardBase(g2, engine);
        paintExtras(g2);
        if (phase == Phase.CHOOSING) {
            drawChooser(g2);
        } else {
            if (gameOver) {
                drawOver(g2);
            }
            drawStatus(g2);
        }
        drawLobbyButton(g2, lobbyHot);
        g2.dispose();
        raw.dispose();
    }

    /** 钩子：棋子之上的棋种私有绘制（五子棋连线红圈、围棋最后一手标记）。 */
    protected void paintExtras(Graphics2D g2) {
    }

    private void drawChooser(Graphics2D g2) {
        drawVeil(g2, 150);

        g2.setColor(Color.WHITE);
        g2.setFont(new Font("SansSerif", Font.BOLD, 24));
        String title = game().label() + " · " + chooserTitle();
        int tw = g2.getFontMetrics().stringWidth(title);
        g2.drawString(title, (boardW() - tw) / 2, levelButtons[0].y - 40);

        String[] subs = levelSubs();
        String stats = "已进化 " + profile.games() + " 局 · 你的胜率 "
                + Math.round(profile.humanWinRate() * 100) + "%";

        for (int i = 0; i < levelButtons.length; i++) {
            Rectangle b = levelButtons[i];
            String sub = i == AiLevel.ADVANCED.ordinal() ? stats : subs[i];
            drawLevelButton(g2, b, AiLevel.values()[i].label(), sub, i == hover);
        }
        drawChooserExtras(g2);
    }

    /** 终局覆盖层：纱幕 + 居中卡片（结果 / 再来一局 / 换难度）。 */
    private void drawOver(Graphics2D g2) {
        drawVeil(g2, 120);
        Rectangle card = cardRect();
        drawCard(g2, card);

        String title = overTitle();
        g2.setColor(Color.WHITE);
        g2.setFont(new Font("SansSerif", Font.BOLD, 26));
        int tw = g2.getFontMetrics().stringWidth(title);
        g2.drawString(title, card.x + (CARD_W - tw) / 2, card.y + 56);

        String sub = overSub();
        g2.setFont(new Font("SansSerif", Font.PLAIN, 12));
        g2.setColor(new Color(210, 200, 180));
        int sw = g2.getFontMetrics().stringWidth(sub);
        g2.drawString(sub, card.x + (CARD_W - sw) / 2, card.y + 80);

        String[] names = {"下一局", "换难度"};
        String[] subs = {"同难度重开 (R)", "回选择层 (F1)"};
        for (int i = 0; i < overButtons.length; i++) {
            drawButton(g2, overButtons[i], names[i], subs[i], i == hover);
        }
    }

    private void drawStatus(Graphics2D g2) {
        String text = statusText();
        Color fg = notice != null ? new Color(255, 210, 120) : Color.WHITE;
        drawStatusPill(g2, text, fg);
    }

    /** 钩子：选择层三个难度按钮的副注（高级那格会被战绩覆盖）。 */
    protected abstract String[] levelSubs();

    protected void drawChooserExtras(Graphics2D g2) {
    }

    protected String chooserTitle() {
        return "选择难度";
    }

    /** 钩子：左下角状态条文案。 */
    protected abstract String statusText();

    /** 钩子：终局卡片大标题。 */
    protected abstract String overTitle();

    /** 钩子：终局卡片副注。 */
    protected abstract String overSub();

    protected void recordResult(StoneColor winner) {
        profile.recordResult(winner);
        profile.save();
    }
}
