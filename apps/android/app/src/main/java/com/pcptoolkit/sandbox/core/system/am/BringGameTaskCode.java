package com.pcptoolkit.sandbox.core.system.am;

/** 将指定沙箱游戏任务带到前台的结果码。 */
public final class BringGameTaskCode {
    public static final int MOVED = 0;
    public static final int NO_RETURNABLE_TASK = 1;
    public static final int STARTING = 2;
    public static final int UNKNOWN = 3;
    public static final int FAILED = 4;

    private BringGameTaskCode() {
    }
}
