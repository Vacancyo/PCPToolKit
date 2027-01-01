package com.pcptoolkit.sandbox.core.system.am;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class GameTaskLivenessTest {
    private static boolean live(boolean finished, boolean token, boolean process,
                                int user, int processUser, boolean info,
                                String pkg, String processPkg, boolean alive) {
        return GameTaskLiveness.isLiveActivity(
                finished, token, process, user, processUser, info, pkg, processPkg, alive);
    }

    @Test
    public void onlyLiveCurrentProcessWithMatchingPackageAndTokenIsReturnable() {
        assertTrue(live(false, true, true, 0, 0, true, "game.pkg", "game.pkg", true));
        assertFalse("finished", live(true, true, true, 0, 0, true, "game.pkg", "game.pkg", true));
        assertFalse("null token", live(false, false, true, 0, 0, true, "game.pkg", "game.pkg", true));
        assertFalse("null process", live(false, true, false, 0, 0, true, "game.pkg", "game.pkg", true));
        assertFalse("dead binder", live(false, true, true, 0, 0, true, "game.pkg", "game.pkg", false));
        assertFalse("user mismatch", live(false, true, true, 0, 1, true, "game.pkg", "game.pkg", true));
        assertFalse("package mismatch", live(false, true, true, 0, 0, true, "other.pkg", "game.pkg", true));
        assertFalse("null info", live(false, true, true, 0, 0, false, null, "game.pkg", true));
        assertFalse("null package", live(false, true, true, 0, 0, true, null, "game.pkg", true));
    }

    @Test
    public void topMustExactlyMatchRequestedPackageAndUser() {
        assertTrue(GameTaskLiveness.isReturnableTop(true, 0, 0, "game.pkg", "game.pkg"));
        assertFalse(GameTaskLiveness.isReturnableTop(false, 0, 0, "game.pkg", "game.pkg"));
        assertFalse(GameTaskLiveness.isReturnableTop(true, 1, 0, "game.pkg", "game.pkg"));
        assertFalse(GameTaskLiveness.isReturnableTop(true, 0, 0, "game.pkg.extra", "game.pkg"));
        assertFalse(GameTaskLiveness.isReturnableTop(true, 0, 0, null, "game.pkg"));
    }

    @Test
    public void protocolCodesAreDistinctAndStable() {
        assertEquals(0, GameTaskStateCode.NOT_RUNNING);
        assertEquals(1, GameTaskStateCode.PROCESS_ONLY);
        assertEquals(2, GameTaskStateCode.STARTING);
        assertEquals(3, GameTaskStateCode.RETURNABLE);
        assertEquals(4, GameTaskStateCode.UNKNOWN);
        assertNotEquals(GameTaskStateCode.NOT_RUNNING, GameTaskStateCode.UNKNOWN);
        assertEquals(0, BringGameTaskCode.MOVED);
        assertEquals(1, BringGameTaskCode.NO_RETURNABLE_TASK);
        assertEquals(2, BringGameTaskCode.STARTING);
        assertEquals(3, BringGameTaskCode.UNKNOWN);
        assertEquals(4, BringGameTaskCode.FAILED);
    }

    @Test public void hostLaunchRecoversOnlyTasklessLiveProcesses() {
        assertEquals(GameTaskLiveness.HostLaunchAction.RESTART,
                GameTaskLiveness.hostLaunchAction(GameTaskStateCode.PROCESS_ONLY));
        assertEquals(GameTaskLiveness.HostLaunchAction.START,
                GameTaskLiveness.hostLaunchAction(GameTaskStateCode.NOT_RUNNING));
        assertEquals(GameTaskLiveness.HostLaunchAction.RETURN,
                GameTaskLiveness.hostLaunchAction(GameTaskStateCode.RETURNABLE));
        assertEquals(GameTaskLiveness.HostLaunchAction.WAIT,
                GameTaskLiveness.hostLaunchAction(GameTaskStateCode.STARTING));
        assertEquals(GameTaskLiveness.HostLaunchAction.REJECT,
                GameTaskLiveness.hostLaunchAction(GameTaskStateCode.UNKNOWN));
        assertEquals(GameTaskLiveness.HostLaunchAction.REJECT,
                GameTaskLiveness.hostLaunchAction(-1));
    }

    @Test public void pendingLaunchBlocksNewLaunch() {
        assertEquals(BringGameTaskCode.STARTING, GameTaskLiveness.noTargetResult(true));
        assertEquals(BringGameTaskCode.NO_RETURNABLE_TASK, GameTaskLiveness.noTargetResult(false));
    }
}
