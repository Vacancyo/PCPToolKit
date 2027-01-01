package com.pcptoolkit.sandbox.framework.client;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ProviderInfo;
import android.os.Bundle;
import android.os.DeadObjectException;
import android.os.IBinder;
import android.os.RemoteException;

import com.pcptoolkit.sandbox.app.SandboxActivityThread;
import com.pcptoolkit.sandbox.core.system.ServiceManager;
import com.pcptoolkit.sandbox.core.system.am.ISandboxActivityManagerService;
import com.pcptoolkit.sandbox.core.system.am.GameTaskStateCode;
import com.pcptoolkit.sandbox.core.system.am.BringGameTaskCode;
import com.pcptoolkit.sandbox.entity.AppConfig;
import com.pcptoolkit.sandbox.entity.UnbindRecord;
import com.pcptoolkit.sandbox.entity.am.PendingResultData;
import com.pcptoolkit.sandbox.entity.am.RunningAppProcessInfo;
import com.pcptoolkit.sandbox.entity.am.RunningServiceInfo;
import com.pcptoolkit.sandbox.utils.Slog;


public class SandboxActivityManager extends SandboxServiceClient<ISandboxActivityManagerService> {
    private static final String TAG = "SandboxActivityManager";
    private static final SandboxActivityManager INSTANCE = new SandboxActivityManager();

    public static SandboxActivityManager get() {
        return INSTANCE;
    }

    @Override
    protected String getServiceName() {
        return ServiceManager.ACTIVITY_MANAGER;
    }

    public AppConfig initProcess(String packageName, String processName, int userId) {
        int retryCount = 0;
        final int maxRetries = 3;
        
        while (retryCount < maxRetries) {
            try {
                ISandboxActivityManagerService service = getService();
                if (service != null) {
                    AppConfig result = service.initProcess(packageName, processName, userId);
                    if (result != null) {
                        return result;
                    } else {
                        Slog.w(TAG, "initProcess returned null for package: " + packageName + ", process: " + processName + ", retry " + (retryCount + 1) + "/" + maxRetries);
                    }
                } else {
                    Slog.w(TAG, "ActivityManager service is null for initProcess, retry " + (retryCount + 1) + "/" + maxRetries);
                }
            } catch (DeadObjectException e) {
                Slog.w(TAG, "ActivityManager service died during initProcess, clearing cache and retrying " + (retryCount + 1) + "/" + maxRetries, e);
                clearDeadServiceCache();
                try {
                    Thread.sleep(100);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    break;
                }
            } catch (RemoteException e) {
                Slog.e(TAG, "RemoteException in initProcess", e);
                break;
            } catch (Exception e) {
                Slog.e(TAG, "Unexpected error in initProcess", e);
                break;
            }
            retryCount++;
        }
        
        Slog.e(TAG, "Failed to initProcess after " + maxRetries + " retries for package: " + packageName + ", process: " + processName);
        return null;
    }

    public void restartProcess(String packageName, String processName, int userId) {
        try {
            ISandboxActivityManagerService service = getService();
            if (service != null) {
                service.restartProcess(packageName, processName, userId);
            }
        } catch (RemoteException e) {
            e.printStackTrace();
        }
    }

    public void setGameSpeed(float speed) {
        try {
            ISandboxActivityManagerService service = getService();
            if (service != null) {
                service.setGameSpeed(speed);
            }
        } catch (RemoteException e) {
            Slog.e(TAG, "setGameSpeed failed", e);
        }
    }

    public void startActivity(Intent intent, int userId) {
        startActivityDispatch(intent, userId);
    }

    /** 返回启动请求是否已送达服务端（不表示目标 Activity 已创建或已运行）。 */
    public boolean startActivityDispatch(Intent intent, int userId) {
        int retryCount = 0;
        final int maxRetries = 3;
        
        while (retryCount < maxRetries) {
            try {
                ISandboxActivityManagerService service = getService();
                if (service != null) {
                    service.startActivity(intent, userId);
                    return true;
                } else {
                    Slog.w(TAG, "ActivityManager service is null, retry " + (retryCount + 1) + "/" + maxRetries);
                    
                    try {
                        Thread.sleep(200 * (retryCount + 1)); 
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        return false;
                    }
                }
            } catch (DeadObjectException e) {
                Slog.w(TAG, "ActivityManager service died, clearing cache and retrying " + (retryCount + 1) + "/" + maxRetries);
                clearDeadServiceCache();
                try {
                    Thread.sleep(100); 
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return false;
                }
            } catch (RemoteException e) {
                Slog.e(TAG, "RemoteException in startActivity", e);
                return false;
            } catch (Exception e) {
                Slog.e(TAG, "Unexpected error in startActivity", e);
                return false;
            }
            retryCount++;
        }
        
        Slog.e(TAG, "Failed to start activity after " + maxRetries + " retries");
        return false;
    }

    /** 查询指定虚拟包/用户当前可返回的游戏任务状态；IPC 失败返回 UNKNOWN。 */
    public int queryGameTaskState(String packageName, int userId) {
        for (int retry = 0; retry < 2; retry++) {
            try {
                ISandboxActivityManagerService service = getService();
                if (service == null) {
                    return GameTaskStateCode.UNKNOWN;
                }
                return service.queryGameTaskState(packageName, userId);
            } catch (DeadObjectException e) {
                clearDeadServiceCache();
                try {
                    Thread.sleep(80);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return GameTaskStateCode.UNKNOWN;
                }
            } catch (RemoteException e) {
                Slog.w(TAG, "queryGameTaskState failed", e);
                return GameTaskStateCode.UNKNOWN;
            } catch (Exception e) {
                Slog.w(TAG, "queryGameTaskState unexpected error", e);
                return GameTaskStateCode.UNKNOWN;
            }
        }
        return GameTaskStateCode.UNKNOWN;
    }

    /** 把已有有效游戏任务带到前台；失败返回 BringGameTaskCode.UNKNOWN。 */
    public int bringGameTaskToFront(String packageName, int userId) {
        for (int retry = 0; retry < 2; retry++) {
            try {
                ISandboxActivityManagerService service = getService();
                if (service == null) {
                    return BringGameTaskCode.UNKNOWN;
                }
                return service.bringGameTaskToFront(packageName, userId);
            } catch (DeadObjectException e) {
                clearDeadServiceCache();
                try {
                    Thread.sleep(80);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return BringGameTaskCode.UNKNOWN;
                }
            } catch (RemoteException e) {
                Slog.w(TAG, "bringGameTaskToFront failed", e);
                return BringGameTaskCode.UNKNOWN;
            } catch (Exception e) {
                Slog.w(TAG, "bringGameTaskToFront unexpected error", e);
                return BringGameTaskCode.UNKNOWN;
            }
        }
        return BringGameTaskCode.UNKNOWN;
    }

    public int startActivityAms(int userId, Intent intent, String resolvedType, IBinder resultTo, String resultWho, int requestCode, int flags, Bundle options) {
        int retryCount = 0;
        final int maxRetries = 3;
        
        while (retryCount < maxRetries) {
            try {
                ISandboxActivityManagerService service = getService();
                if (service != null) {
                    return service.startActivityAms(userId, intent, resolvedType, resultTo, resultWho, requestCode, flags, options);
                } else {
                    Slog.w(TAG, "ActivityManager service is null, retry " + (retryCount + 1) + "/" + maxRetries);
                }
            } catch (DeadObjectException e) {
                Slog.w(TAG, "ActivityManager service died, clearing cache and retrying " + (retryCount + 1) + "/" + maxRetries);
                clearDeadServiceCache();
                try {
                    Thread.sleep(100);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    break;
                }
            } catch (RemoteException e) {
                Slog.e(TAG, "RemoteException in startActivityAms", e);
                break;
            } catch (Exception e) {
                Slog.e(TAG, "Unexpected error in startActivityAms", e);
                break;
            }
            retryCount++;
        }
        
        Slog.e(TAG, "Failed to start activity AMS after " + maxRetries + " retries");
        return -1;
    }

    public int startActivities(int userId, Intent[] intent, String[] resolvedType, IBinder resultTo, Bundle options) {
        try {
            ISandboxActivityManagerService service = getService();
            if (service != null) {
                return service.startActivities(userId, intent, resolvedType, resultTo, options);
            }
        } catch (RemoteException e) {
            e.printStackTrace();
        }
        return -1;
    }

    public ComponentName startService(Intent intent, String resolvedType, boolean requireForeground, int userId) {
        int retryCount = 0;
        final int maxRetries = 3;
        
        while (retryCount < maxRetries) {
            try {
                ISandboxActivityManagerService service = getService();
                if (service != null) {
                    return service.startService(intent, resolvedType, requireForeground, userId);
                } else {
                    Slog.w(TAG, "ActivityManager service is null, retry " + (retryCount + 1) + "/" + maxRetries);
                }
            } catch (DeadObjectException e) {
                Slog.w(TAG, "ActivityManager service died, clearing cache and retrying " + (retryCount + 1) + "/" + maxRetries);
                clearDeadServiceCache();
                try {
                    Thread.sleep(100);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    break;
                }
            } catch (RemoteException e) {
                Slog.e(TAG, "RemoteException in startService", e);
                break;
            } catch (Exception e) {
                Slog.e(TAG, "Unexpected error in startService", e);
                break;
            }
            retryCount++;
        }
        
        Slog.e(TAG, "Failed to start service after " + maxRetries + " retries");
        return null;
    }

    public int stopService(Intent intent, String resolvedType, int userId) {
        try {
            ISandboxActivityManagerService service = getService();
            if (service != null) {
                return service.stopService(intent, resolvedType, userId);
            }
        } catch (RemoteException e) {
            e.printStackTrace();
        }
        return -1;
    }

    public Intent bindService(Intent service, IBinder binder, String resolvedType, int userId) {
        try {
            ISandboxActivityManagerService serviceManager = getService();
            if (serviceManager != null) {
                return serviceManager.bindService(service, binder, resolvedType, userId);
            }
        } catch (RemoteException e) {
            e.printStackTrace();
        }
        return null;
    }

    public void unbindService(IBinder binder, int userId) {
        try {
            ISandboxActivityManagerService service = getService();
            if (service != null) {
                service.unbindService(binder, userId);
            }
        } catch (RemoteException e) {
            e.printStackTrace();
        }
    }

    public void stopServiceToken(ComponentName componentName, IBinder token, int userId) {
        try {
            ISandboxActivityManagerService service = getService();
            if (service != null) {
                service.stopServiceToken(componentName, token, userId);
            }
        } catch (RemoteException e) {
            e.printStackTrace();
        }
    }

    public void onStartCommand(Intent proxyIntent, int userId) {
        try {
            ISandboxActivityManagerService service = getService();
            if (service != null) {
                service.onStartCommand(proxyIntent, userId);
            }
        } catch (RemoteException e) {
            e.printStackTrace();
        }
    }

    public UnbindRecord onServiceUnbind(Intent proxyIntent, int userId) {
        try {
            ISandboxActivityManagerService service = getService();
            if (service != null) {
                return service.onServiceUnbind(proxyIntent, userId);
            }
        } catch (RemoteException e) {
            e.printStackTrace();
        }
        return null;
    }

    public void onServiceDestroy(Intent proxyIntent, int userId) {
        try {
            ISandboxActivityManagerService service = getService();
            if (service != null) {
                service.onServiceDestroy(proxyIntent, userId);
            }
        } catch (RemoteException e) {
            e.printStackTrace();
        }
    }

    public IBinder acquireContentProviderClient(ProviderInfo providerInfo) {
        try {
            ISandboxActivityManagerService service = getService();
            if (service != null) {
                return service.acquireContentProviderClient(providerInfo);
            } else {
                Slog.w(TAG, "ActivityManager service is null for acquireContentProviderClient");
            }
        } catch (DeadObjectException e) {
            Slog.w(TAG, "ActivityManager service died during acquireContentProviderClient, clearing cache", e);
            clearDeadServiceCache();
        } catch (RemoteException e) {
            Slog.e(TAG, "RemoteException in acquireContentProviderClient", e);
        } catch (Exception e) {
            Slog.e(TAG, "Unexpected error in acquireContentProviderClient", e);
        }
        return null;
    }

    public Intent sendBroadcast(Intent intent, String resolvedType, int userId) {
        try {
            ISandboxActivityManagerService service = getService();
            if (service != null) {
                return service.sendBroadcast(intent, resolvedType, userId);
            }
        } catch (RemoteException e) {
            e.printStackTrace();
        }
        return null;
    }

    public IBinder peekService(Intent intent, String resolvedType, int userId) {
        try {
            ISandboxActivityManagerService service = getService();
            if (service != null) {
                return service.peekService(intent, resolvedType, userId);
            }
        } catch (RemoteException e) {
            e.printStackTrace();
        }
        return null;
    }

    public void onActivityCreated(int taskId, IBinder token, IBinder activityRecord) {
        try {
            ISandboxActivityManagerService service = getService();
            if (service != null) {
                service.onActivityCreated(taskId, token, activityRecord);
            }
        } catch (RemoteException e) {
            e.printStackTrace();
        }
    }

    public void onActivityResumed(IBinder token) {
        try {
            ISandboxActivityManagerService service = getService();
            if (service != null) {
                service.onActivityResumed(token);
            }
        } catch (RemoteException e) {
            e.printStackTrace();
        }
    }

    public void onActivityDestroyed(IBinder token) {
        try {
            ISandboxActivityManagerService service = getService();
            if (service != null) {
                service.onActivityDestroyed(token);
            }
        } catch (RemoteException e) {
            e.printStackTrace();
        }
    }

    public void onFinishActivity(IBinder token) {
        try {
            ISandboxActivityManagerService service = getService();
            if (service != null) {
                service.onFinishActivity(token);
            }
        } catch (RemoteException e) {
            e.printStackTrace();
        }
    }

    public RunningAppProcessInfo getRunningAppProcesses(String callerPackage, int userId) throws RemoteException {
        try {
            return getService().getRunningAppProcesses(callerPackage, userId);
        } catch (RemoteException e) {
            e.printStackTrace();
        }
        return null;
    }

    public RunningServiceInfo getRunningServices(String callerPackage, int userId) throws RemoteException {
        try {
            return getService().getRunningServices(callerPackage, userId);
        } catch (RemoteException e) {
            e.printStackTrace();
        }
        return null;
    }

    public void scheduleBroadcastReceiver(Intent intent, PendingResultData pendingResultData, int userId) throws RemoteException {
        getService().scheduleBroadcastReceiver(intent, pendingResultData, userId);
    }

    public void finishBroadcast(PendingResultData data) {
        try {
            getService().finishBroadcast(data);
        } catch (RemoteException e) {
            e.printStackTrace();
        }
    }

    public String getCallingPackage(IBinder token, int userId) {
        try {
            return getService().getCallingPackage(token, userId);
        } catch (RemoteException e) {
            e.printStackTrace();
        }
        return null;
    }

    public ComponentName getCallingActivity(IBinder token, int userId) {
        try {
            return getService().getCallingActivity(token, userId);
        } catch (RemoteException e) {
            e.printStackTrace();
        }
        return null;
    }

    public void getIntentSender(IBinder target, String packageName, int uid) {
        try {
            getService().getIntentSender(target, packageName, uid, SandboxActivityThread.getUserId());
        } catch (RemoteException e) {
            e.printStackTrace();
        }
    }

    public String getPackageForIntentSender(IBinder target) {
        try {
            return getService().getPackageForIntentSender(target, SandboxActivityThread.getUserId());
        } catch (RemoteException e) {
            e.printStackTrace();
        }
        return null;
    }

    public int getUidForIntentSender(IBinder target) {
        try {
            return getService().getUidForIntentSender(target, SandboxActivityThread.getUserId());
        } catch (RemoteException e) {
            e.printStackTrace();
        }
        return -1;
    }
}
