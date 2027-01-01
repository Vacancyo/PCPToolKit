package com.pcptoolkit.sandbox.core.system.pm;


import android.os.Parcel;
import android.os.Parcelable;
import android.util.AtomicFile;

import java.io.FileNotFoundException;
import java.util.HashMap;
import java.util.Map;

import com.pcptoolkit.sandbox.core.env.SandboxEnvironment;
import com.pcptoolkit.sandbox.utils.FileUtils;
import com.pcptoolkit.sandbox.utils.Slog;


public final class SharedUserSetting implements Parcelable {
    public static final String TAG = "SharedUserSetting";
    public static final Map<String, SharedUserSetting> sharedUsers = new HashMap<>();

    String name;
    int userId;

    
    
    int seInfoTargetSdkVersion;

    SharedUserSetting(String _name) {
        name = _name;
    }

    SharedUserSetting() {
        
    }

    @Override
    public String toString() {
        return "SharedUserSetting{" + Integer.toHexString(System.identityHashCode(this)) + " "
                + name + "/" + userId + "}";
    }

    public static boolean saveSharedUsers() {
        Parcel parcel = Parcel.obtain();
        try {
            parcel.writeMap(sharedUsers);
            FileUtils.writeAtomicParcel(SandboxEnvironment.getSharedUserConf(), parcel);
            return true;
        } catch (Exception e) {
            Slog.w(TAG, "Unable to save shared-user metadata", e);
            return false;
        } finally {
            parcel.recycle();
        }
    }

    public static void loadSharedUsers() {
        Parcel parcel = Parcel.obtain();
        try {
            byte[] sharedUsersBytes = new AtomicFile(SandboxEnvironment.getSharedUserConf()).readFully();
            if (sharedUsersBytes.length == 0) return;
            parcel.unmarshall(sharedUsersBytes, 0, sharedUsersBytes.length);
            parcel.setDataPosition(0);

            HashMap hashMap = parcel.readHashMap(SharedUserSetting.class.getClassLoader());
            synchronized (sharedUsers) {
                sharedUsers.clear();
                sharedUsers.putAll(hashMap);
            }
        } catch (FileNotFoundException absent) {
            // First run.
        } catch (Exception e) {
            Slog.w(TAG, "Unreadable shared-user metadata; preserving original file", e);
            synchronized (sharedUsers) {
                sharedUsers.clear();
            }
        } finally {
            parcel.recycle();
        }
    }

    @Override
    public int describeContents() {
        return 0;
    }

    @Override
    public void writeToParcel(Parcel dest, int flags) {
        dest.writeString(this.name);
        dest.writeInt(this.userId);
        dest.writeInt(this.seInfoTargetSdkVersion);
    }

    public void readFromParcel(Parcel source) {
        this.name = source.readString();
        this.userId = source.readInt();
        this.seInfoTargetSdkVersion = source.readInt();
    }

    public static final Parcelable.Creator<SharedUserSetting> CREATOR = new Parcelable.Creator<SharedUserSetting>() {
        @Override
        public SharedUserSetting createFromParcel(Parcel source) {
            SharedUserSetting setting = new SharedUserSetting();
            setting.readFromParcel(source);
            return setting;
        }

        @Override
        public SharedUserSetting[] newArray(int size) {
            return new SharedUserSetting[size];
        }
    };
}
