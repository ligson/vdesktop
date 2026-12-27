package org.ligson.chess.ui;

import javax.swing.JOptionPane;

/**
 * 默认的离开询问：三选项对话框（保存进度并离开 / 不保存离开 / 留在棋盘）。
 */
public class JOptionPaneSavePrompt implements SavePrompt {

    @Override
    public Choice ask(GameHostPanel panel) {
        String message = panel.game().label()
                + " 对局还没下完。可以保存进度，之后切换到其他棋种，再回来继续。\n"
                + "现在要离开棋盘回大厅吗？";
        Object[] options = {"保存进度并离开", "不保存离开", "留在棋盘"};
        int r = JOptionPane.showOptionDialog(panel, message, "离开对局",
                JOptionPane.YES_NO_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE,
                null, options, options[2]);
        if (r == 0) {
            return Choice.SAVE;
        }
        if (r == 1) {
            return Choice.DISCARD;
        }
        return Choice.STAY;
    }
}
