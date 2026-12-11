package org.ligson.chess;

import org.ligson.chess.ui.GamePanel;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;

/**
 * 手谈（棋类对弈合集）入口，当前收录：五子棋人机对战。
 *
 * 运行: mvn compile exec:java  或  java -cp target/classes org.ligson.chess.Main
 * 操作: 鼠标落子 | F1 重开 | F2 悔棋
 */
public class Main {

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("手谈 - 五子棋 人机对战");
            GamePanel panel = new GamePanel();
            frame.setContentPane(panel);
            frame.setResizable(false);
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.pack();
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
            panel.requestFocusInWindow();
        });
    }
}