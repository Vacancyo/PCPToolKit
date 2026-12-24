package top.niunaijun.blackbox.core.system.am;

/** 服务端对指定沙箱游戏任务状态的统一编码，Kotlin 与 AIDL 共用同一组值。 */
public final class GameTaskStateCode {
    public static final int NOT_RUNNING = 0;
    public static final int PROCESS_ONLY = 1;
    public static final int STARTING = 2;
    public static final int RETURNABLE = 3;
    public static final int UNKNOWN = 4;

    private GameTaskStateCode() {
    }
}
