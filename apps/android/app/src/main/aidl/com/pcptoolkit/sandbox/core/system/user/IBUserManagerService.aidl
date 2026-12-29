// IBUserManagerService.aidl
package com.pcptoolkit.sandbox.core.system.user;

// Declare any non-default types here with import statements
import com.pcptoolkit.sandbox.core.system.user.SandboxUserInfo;
import java.util.List;


interface IBUserManagerService {
    SandboxUserInfo getUserInfo(int userId);
    boolean exists(int userId);
    SandboxUserInfo createUser(int userId);
    List<SandboxUserInfo> getUsers();
    void deleteUser(int userId);
}
