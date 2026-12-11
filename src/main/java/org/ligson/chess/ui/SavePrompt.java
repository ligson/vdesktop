package org.ligson.chess.ui;

/**
 * 对局中途离开（回大厅/切棋种）时的询问："保存进度走 / 不存走 / 留下"。
 * 做成接口是为了测试可注入，不必弹真对话框。
 */
public interface SavePrompt {

    enum Choice { SAVE, DISCARD, STAY }

    Choice ask(GameHostPanel panel);
}