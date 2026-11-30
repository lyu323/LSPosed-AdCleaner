package com.yuanbao.adcleaner.ui;

/** 应用选择器里的一行数据（v2.1.0 带分类） */
public final class AppInfo {
    public static final String USER = "user";
    public static final String SYSTEM = "system";
    public static final String GAME = "game";

    public final String packageName;
    public final String label;
    public final String category;
    public boolean checked;

    public AppInfo(String packageName, String label, String category) {
        this.packageName = packageName;
        this.label = label;
        this.category = category;
    }

    public String categoryLabel() {
        if (GAME.equals(category)) return "游戏";
        if (SYSTEM.equals(category)) return "系统";
        return "用户";
    }
}
