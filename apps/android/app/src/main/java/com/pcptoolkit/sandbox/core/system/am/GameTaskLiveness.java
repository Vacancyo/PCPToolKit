package com.pcptoolkit.sandbox.core.system.am;

/** 游戏任务可返回性的纯判定规则，ActivityStack 与单元测试共用同一实现。 */
public final class GameTaskLiveness {
    private GameTaskLiveness() {
    }

    public static boolean isLiveActivity(
            boolean finished,
            boolean hasToken,
            boolean hasProcess,
            int activityUserId,
            int processUserId,
            boolean hasInfo,
            String activityPackage,
            String processPackage,
            boolean processLive
    ) {
        return !finished
                && hasToken
                && hasProcess
                && activityUserId == processUserId
                && hasInfo
                && activityPackage != null
                && activityPackage.equals(processPackage)
                && processLive;
    }

    public static boolean isReturnableTop(
            boolean liveActivity,
            int activityUserId,
            int requestedUserId,
            String activityPackage,
            String requestedPackage
    ) {
        return liveActivity
                && activityUserId == requestedUserId
                && activityPackage != null
                && activityPackage.equals(requestedPackage);
    }

    enum HostLaunchAction { RETURN, WAIT, RESTART, START, REJECT }

    static HostLaunchAction hostLaunchAction(int state) {
        switch (state) {
            case GameTaskStateCode.RETURNABLE: return HostLaunchAction.RETURN;
            case GameTaskStateCode.STARTING: return HostLaunchAction.WAIT;
            case GameTaskStateCode.PROCESS_ONLY: return HostLaunchAction.RESTART;
            case GameTaskStateCode.NOT_RUNNING: return HostLaunchAction.START;
            default: return HostLaunchAction.REJECT;
        }
    }

    static int noTargetResult(boolean pending) {
        return pending ? BringGameTaskCode.STARTING : BringGameTaskCode.NO_RETURNABLE_TASK;
    }
}
