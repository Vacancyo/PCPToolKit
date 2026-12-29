package com.pcptoolkit.sandbox.compat.android;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;

import com.pcptoolkit.sandbox.mirror.android.app.MirrorActivity;
import com.pcptoolkit.sandbox.mirror.android.app.MirrorActivityManagerNative;
import com.pcptoolkit.sandbox.mirror.android.app.MirrorIActivityManager;
import com.pcptoolkit.sandbox.mirror.android.app.MirrorIActivityManagerL;
import com.pcptoolkit.sandbox.mirror.android.app.MirrorIActivityManagerN;

public class ActivityManagerCompat {
	
	public static final int SERVICE_DONE_EXECUTING_ANON = 0;
	
	public static final int SERVICE_DONE_EXECUTING_START = 1;
	
	public static final int SERVICE_DONE_EXECUTING_STOP = 2;

























	
	public static final int INTENT_SENDER_BROADCAST = 1;

	
	public static final int INTENT_SENDER_ACTIVITY = 2;

	
	public static final int INTENT_SENDER_ACTIVITY_RESULT = 3;

	
	public static final int INTENT_SENDER_SERVICE = 4;

	
	public static final int USER_OP_SUCCESS = 0;

	public static final int START_FLAG_DEBUG = 1<<1;
	public static final int START_FLAG_TRACK_ALLOCATION = 1<<2;
	public static final int START_FLAG_NATIVE_DEBUGGING = 1<<3;

	public static boolean finishActivity(IBinder token, int code, Intent data) {
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
			return MirrorIActivityManagerN.get(MirrorActivityManagerNative.get().getDefault()).finishActivity(
					token, code, data, 0);
		} else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
			return MirrorIActivityManagerL.get(MirrorActivityManagerNative.get().getDefault()).finishActivity(
						token, code, data, false);
		}
		return false;
	}


    public static void setActivityOrientation(Activity activity, int orientation) {
        try {
            activity.setRequestedOrientation(orientation);
        } catch (Throwable e) {
            e.printStackTrace();
            
            Activity parent =  MirrorActivity.get(activity).mParent();
            while (true) {
				Activity tmp = MirrorActivity.get(parent).mParent();
				if (tmp != null) {
					parent = tmp;
				} else {
					break;
				}
			}
            IBinder token = MirrorActivity.get(parent).mToken();
            try {
				MirrorIActivityManager.get(MirrorActivityManagerNative.get().getDefault()).setRequestedOrientation(token, orientation);
            }catch (Throwable ex){
                ex.printStackTrace();
            }
        }
    }
}
