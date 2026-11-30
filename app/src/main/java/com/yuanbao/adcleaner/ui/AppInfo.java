package com.yuanbao.adcleaner.ui;

/** 应用选择器里的一行数据 */
public final class AppInfo {
    public final String packageName;
    public final String label;
    public final boolean system;
    public boolean checked;

    public AppInfo(String packageName, String label, boolean system) {
        this.packageName = packageName;
        this.label = label;
        this.system = system;
    }
}
