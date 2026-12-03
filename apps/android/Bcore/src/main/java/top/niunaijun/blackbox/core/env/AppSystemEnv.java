package top.niunaijun.blackbox.core.env;

import android.content.ComponentName;
import android.os.Build;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;

import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.app.BActivityThread;
import top.niunaijun.blackbox.utils.compat.BuildCompat;


public class AppSystemEnv {
    private static final List<String> sSystemPackages = new ArrayList<>();
    private static final List<String> sSuPackages = new ArrayList<>();

    private static final List<String> sPreInstallPackages = new ArrayList<>();

    /** 小米游戏服务包名，SDK 初始化阶段会尝试绑定。 */
    public static final String XIAOMI_GAME_SERVICE_PACKAGE = "com.xiaomi.gamecenter.sdk.service";
    /** PvZ2 全部渠道包共用此前缀。 */
    private static final String PVZ2_PACKAGE_PREFIX = "com.popcap.pvz2";
    private static final String XIAOMI_TAG = "PcpGameService";

    /**
     * 是否把小米游戏服务转交给宿主处理。
     *
     * 转交时 Binder 调用方只能是宿主包（guest 与宿主同类 UID），而小米游戏服务在宿主侧
     * 校验调用方包名、签名与 AppId，三项必然对不上，初始化返回 1546。所以沙箱里不转交，
     * 让 SDK 探不到该服务、退回到与无小米服务的机型相同的本地初始化路径。
     *
     * 若将来小米 SDK 放宽了调用方校验，把这里改成 true 即可恢复直通。
     */
    private static final boolean ROUTE_XIAOMI_GAME_SERVICE_TO_HOST = false;
    private static volatile int sLastXiaomiRoute = -1;

    static {
        sSystemPackages.add("android");
        sSystemPackages.add("com.google.android.webview");
        sSystemPackages.add("com.google.android.webview.dev");
        sSystemPackages.add("com.google.android.webview.beta");
        sSystemPackages.add("com.google.android.webview.canary");
        sSystemPackages.add("com.android.webview");
        sSystemPackages.add("com.android.camera");
        sSystemPackages.add("com.android.talkback");
        sSystemPackages.add("com.miui.gallery");

        
        sSystemPackages.add("com.google.android.inputmethod.latin");

        // Samsung Health sign-in falls back to Samsung Account or a browser.
        sSystemPackages.add("com.osp.app.signin");
        sSystemPackages.add("com.sec.android.app.sbrowser");
        sSystemPackages.add("com.android.chrome");
        

        
        sSystemPackages.add("com.huawei.webview");

        
        sSystemPackages.add("com.coloros.safecenter");

        
        sSuPackages.add("com.noshufou.android.su");
        sSuPackages.add("com.noshufou.android.su.elite");
        sSuPackages.add("eu.chainfire.supersu");
        sSuPackages.add("com.koushikdutta.superuser");
        sSuPackages.add("com.thirdparty.superuser");
        sSuPackages.add("com.yellowes.su");



        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && Build.VERSION.SDK_INT < 29){
            
        }else{

        }
    }

    public static boolean isOpenPackage(String packageName) {
        return sSystemPackages.contains(packageName) || isHostXiaomiGameService(packageName);
    }

    /**
     * 小米游戏服务：SDK 初始化时会尝试绑定它，并在服务侧校验调用方包名与 AppId。
     * 沙箱内默认把它藏起来，让 SDK 走与未安装小米服务的机型一致的本地初始化路径。
     * PvZ2 的任一渠道包都会命中，其他游戏不受影响。
     */
    public static boolean isHostXiaomiGameService(String packageName) {
        if (!XIAOMI_GAME_SERVICE_PACKAGE.equals(packageName)) {
            return false;
        }
        String guestPackage = BActivityThread.getAppPackageName();
        if (guestPackage == null || !guestPackage.startsWith(PVZ2_PACKAGE_PREFIX)) {
            return false;
        }
        int route = ROUTE_XIAOMI_GAME_SERVICE_TO_HOST ? 1 : 0;
        if (sLastXiaomiRoute != route) {
            sLastXiaomiRoute = route;
            Log.i(XIAOMI_TAG, ROUTE_XIAOMI_GAME_SERVICE_TO_HOST
                    ? "小米游戏服务：转交宿主，SDK 将尝试系统服务初始化"
                    : "小米游戏服务：沙箱内不暴露，SDK 将走本地/账号登录初始化");
        }
        return ROUTE_XIAOMI_GAME_SERVICE_TO_HOST;
    }

    public static boolean isOpenPackage(ComponentName componentName) {
        return componentName != null && isOpenPackage(componentName.getPackageName());
    }

    public static boolean isBlackPackage(String packageName) {
        if (BlackBoxCore.get().isHideRoot() && sSuPackages.contains(packageName)) {
            return true;
        }
        return false;
    }

    public static List<String> getPreInstallPackages() {
        return sPreInstallPackages;
    }
}
