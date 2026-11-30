package com.yuanbao.adcleaner.core;

/**
 * 一条可开关的 Hook 规则。
 * 新增功能只需要往 AdRules 里加一条数据，不用改引擎，方便持续更新。
 */
public final class Rule {

    public final String id;
    public final String title;
    public final String desc;
    /** 引擎分派标识，见 RuleEngine */
    public final String action;
    public final String targetClass;
    public final String targetMethod;
    /** 方法参数类型，支持 "int" / "boolean" / 类名全称 */
    public final String[] paramTypes;
    /** 命中关键字，按 action 不同分别代表资源 id / 文案 / 域名 / 类名 */
    public final String[] keywords;
    public final boolean defaultOn;

    public Rule(String id, String title, String desc, String action,
                String targetClass, String targetMethod,
                String[] paramTypes, String[] keywords, boolean defaultOn) {
        this.id = id;
        this.title = title;
        this.desc = desc;
        this.action = action;
        this.targetClass = targetClass;
        this.targetMethod = targetMethod;
        this.paramTypes = paramTypes;
        this.keywords = keywords;
        this.defaultOn = defaultOn;
    }

    /** SharedPreferences 里对应的开关键 */
    public String key() {
        return "rule_" + id;
    }
}
