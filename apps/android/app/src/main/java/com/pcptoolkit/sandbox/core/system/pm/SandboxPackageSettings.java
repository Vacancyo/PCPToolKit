package com.pcptoolkit.sandbox.core.system.pm;


import android.os.Parcel;
import android.os.Parcelable;
import android.util.AtomicFile;

import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.pcptoolkit.sandbox.core.env.SandboxEnvironment;
import com.pcptoolkit.sandbox.core.system.user.SandboxUserHandle;
import com.pcptoolkit.sandbox.entity.pm.InstallOption;
import com.pcptoolkit.sandbox.utils.CloseUtils;
import com.pcptoolkit.sandbox.utils.FileUtils;


public class SandboxPackageSettings implements Parcelable {
    public SandboxPackage pkg;
    public int appId;
    public InstallOption installOption;
    public Map<Integer, SandboxPackageUserState> userState = new HashMap<>();
    static final SandboxPackageUserState DEFAULT_USER_STATE = new SandboxPackageUserState();

    public SandboxPackageSettings() {
    }

    public List<SandboxPackageUserState> getUserState() {
        return new ArrayList<>(userState.values());
    }

    public List<Integer> getUserIds() {
        return new ArrayList<>(userState.keySet());
    }

    public void setInstalled(boolean inst, int userId) {
        modifyUserState(userId).installed = inst;
    }

    public boolean getInstalled(int userId) {
        return readUserState(userId).installed;
    }

    public boolean getStopped(int userId) {
        return readUserState(userId).stopped;
    }

    public void setStopped(boolean stop, int userId) {
        modifyUserState(userId).stopped = stop;
    }

    public boolean getHidden(int userId) {
        return readUserState(userId).hidden;
    }

    public void setHidden(boolean hidden, int userId) {
        modifyUserState(userId).hidden = hidden;
    }

    public void removeUser(int userId) {
        userState.remove(userId);
    }

    public SandboxPackageUserState readUserState(int userId) {
        SandboxPackageUserState state = userState.get(userId);
        if (state == null) {
            state = new SandboxPackageUserState();
        }
        state = new SandboxPackageUserState(state);
        

        if (userId == SandboxUserHandle.USER_ALL) {
            state.installed = true;
        }
        return state;
    }

    private SandboxPackageUserState modifyUserState(int userId) {
        SandboxPackageUserState state = userState.get(userId);
        if (state == null) {
            state = new SandboxPackageUserState();
            userState.put(userId, state);
        }
        return state;
    }

    public boolean save() {
        synchronized (this) {
            Parcel parcel = Parcel.obtain();
            AtomicFile atomicFile = new AtomicFile(SandboxEnvironment.getPackageConf(pkg.packageName));
            FileOutputStream fileOutputStream = null;
            try {
                writeToParcel(parcel, 0);
                parcel.setDataPosition(0);
                fileOutputStream = atomicFile.startWrite();
                FileUtils.writeParcelToOutput(parcel, fileOutputStream);
                atomicFile.finishWrite(fileOutputStream);
                return true;
            } catch (Throwable e) {
                e.printStackTrace();
                atomicFile.failWrite(fileOutputStream);
                return false;
            } finally {
                parcel.recycle();
                CloseUtils.close(fileOutputStream);
            }
        }
    }

    @Override
    public int describeContents() {
        return 0;
    }

    @Override
    public void writeToParcel(Parcel dest, int flags) {
        dest.writeParcelable(this.pkg, flags);
        dest.writeInt(this.appId);
        dest.writeParcelable(this.installOption, flags);
        dest.writeInt(this.userState.size());
        for (Map.Entry<Integer, SandboxPackageUserState> entry : this.userState.entrySet()) {
            dest.writeValue(entry.getKey());
            dest.writeParcelable(entry.getValue(), flags);
        }
    }

    protected SandboxPackageSettings(Parcel in) {
        this.pkg = in.readParcelable(SandboxPackage.class.getClassLoader());
        this.appId = in.readInt();
        this.installOption = in.readParcelable(InstallOption.class.getClassLoader());
        int userStateSize = in.readInt();
        this.userState = new HashMap<Integer, SandboxPackageUserState>(userStateSize);
        for (int i = 0; i < userStateSize; i++) {
            Integer key = (Integer) in.readValue(Integer.class.getClassLoader());
            SandboxPackageUserState value = in.readParcelable(SandboxPackageUserState.class.getClassLoader());
            this.userState.put(key, value);
        }
    }

    public static final Creator<SandboxPackageSettings> CREATOR = new Creator<SandboxPackageSettings>() {
        @Override
        public SandboxPackageSettings createFromParcel(Parcel source) {
            return new SandboxPackageSettings(source);
        }

        @Override
        public SandboxPackageSettings[] newArray(int size) {
            return new SandboxPackageSettings[size];
        }
    };
}
