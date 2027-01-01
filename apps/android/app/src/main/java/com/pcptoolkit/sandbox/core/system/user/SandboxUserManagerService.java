package com.pcptoolkit.sandbox.core.system.user;

import android.os.Parcel;
import android.os.RemoteException;

import androidx.core.util.AtomicFile;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import com.pcptoolkit.sandbox.core.env.SandboxEnvironment;
import com.pcptoolkit.sandbox.core.system.ISystemService;
import com.pcptoolkit.sandbox.core.system.pm.SandboxPackageManagerService;
import com.pcptoolkit.sandbox.utils.CloseUtils;
import com.pcptoolkit.sandbox.utils.FileUtils;


public class SandboxUserManagerService extends ISandboxUserManagerService.Stub implements ISystemService {
    private static SandboxUserManagerService service = new SandboxUserManagerService();
    public final HashMap<Integer, SandboxUserInfo> users = new HashMap<>();
    public final Object userLock = new Object();

    public static SandboxUserManagerService get() {
        return service;
    }

    @Override
    public void systemReady() {
        scanUserL();
    }

    @Override
    public SandboxUserInfo getUserInfo(int userId) {
        synchronized (userLock) {
            return users.get(userId);
        }
    }

    @Override
    public boolean exists(int userId) {
        synchronized (users) {
            return users.get(userId) != null;
        }
    }

    @Override
    public SandboxUserInfo createUser(int userId) throws RemoteException {
        synchronized (userLock) {
            if (exists(userId)) {
                return getUserInfo(userId);
            }
            return createUserLocked(userId);
        }
    }

    @Override
    public List<SandboxUserInfo> getUsers() {
        synchronized (users) {
            ArrayList<SandboxUserInfo> bUsers = new ArrayList<>();
            for (SandboxUserInfo value : users.values()) {
                if (value.id >= 0) {
                    bUsers.add(value);
                }
            }
            return bUsers;
        }
    }

    public List<SandboxUserInfo> getAllUsers() {
        synchronized (users) {
            return new ArrayList<>(users.values());
        }
    }

    @Override
    public void deleteUser(int userId) throws RemoteException {
        SandboxPackageManagerService.get().deleteUser(userId, () -> {
            synchronized (userLock) {
                synchronized (users) {
                    users.remove(userId);
                    saveUserInfoLocked();
                    FileUtils.deleteDir(SandboxEnvironment.getUserDir(userId));
                    FileUtils.deleteDir(SandboxEnvironment.getExternalUserDir(userId));
                }
            }
        });
    }

    private SandboxUserInfo createUserLocked(int userId) {
        SandboxUserInfo bUserInfo = new SandboxUserInfo();
        bUserInfo.id = userId;
        bUserInfo.status = SandboxUserStatus.ENABLE;
        users.put(userId, bUserInfo);
        synchronized (users) {
            saveUserInfoLocked();
        }
        return bUserInfo;
    }

    private void saveUserInfoLocked() {
        Parcel parcel = Parcel.obtain();
        AtomicFile atomicFile = new AtomicFile(SandboxEnvironment.getUserInfoConf());
        FileOutputStream fileOutputStream = null;
        try {
            ArrayList<SandboxUserInfo> bUsers = new ArrayList<>(users.values());
            parcel.writeTypedList(bUsers);
            try {
                fileOutputStream = atomicFile.startWrite();
                FileUtils.writeParcelToOutput(parcel, fileOutputStream);
                atomicFile.finishWrite(fileOutputStream);
            } catch (IOException e) {
                e.printStackTrace();
                atomicFile.failWrite(fileOutputStream);
            } finally {
                CloseUtils.close(fileOutputStream);
            }
        } finally {
            parcel.recycle();
        }
    }

    private void scanUserL() {
        synchronized (userLock) {
            Parcel parcel = Parcel.obtain();
            InputStream is = null;
            try {
                File userInfoConf = SandboxEnvironment.getUserInfoConf();
                if (!userInfoConf.exists()) {
                    return;
                }
                is = new FileInputStream(SandboxEnvironment.getUserInfoConf());
                byte[] bytes = FileUtils.toByteArray(is);
                parcel.unmarshall(bytes, 0, bytes.length);
                parcel.setDataPosition(0);

                ArrayList<SandboxUserInfo> loadUsers = parcel.createTypedArrayList(SandboxUserInfo.CREATOR);
                if (loadUsers == null)
                    return;
                synchronized (users) {
                    users.clear();
                    for (SandboxUserInfo loadUser : loadUsers) {
                        users.put(loadUser.id, loadUser);
                    }
                }
            } catch (Exception e) {
                e.printStackTrace();
            } finally {
                parcel.recycle();
                CloseUtils.close(is);
            }
        }
    }
}