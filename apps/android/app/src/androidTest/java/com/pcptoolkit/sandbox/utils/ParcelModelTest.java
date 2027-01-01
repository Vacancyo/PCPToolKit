package com.pcptoolkit.sandbox.utils;

import android.accounts.Account;
import android.os.Parcel;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.pcptoolkit.sandbox.core.system.accounts.SandboxUserAccounts;
import com.pcptoolkit.sandbox.core.system.pm.SandboxPackage;
import com.pcptoolkit.sandbox.core.system.pm.SandboxPackageUserState;
import com.pcptoolkit.sandbox.entity.pm.InstallOption;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.HashMap;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class ParcelModelTest {
    @Test public void readsCurrentModelsAndNullWithoutMovingPastObject() {
        Parcel parcel = Parcel.obtain();
        try {
            InstallOption option = InstallOption.installByStorage();
            SandboxPackageUserState state = SandboxPackageUserState.create();
            state.hidden = true;
            state.stopped = false;
            parcel.writeParcelable(option, 0);
            parcel.writeParcelable(state, 0);
            parcel.writeParcelable(null, 0);
            parcel.writeInt(812);
            parcel.setDataPosition(0);
            InstallOption decodedOption = parcel.readParcelable(InstallOption.class.getClassLoader());
            assertEquals(option.flags, decodedOption.flags);
            SandboxPackageUserState decoded = parcel.readParcelable(SandboxPackageUserState.class.getClassLoader());
            assertTrue(decoded.installed);
            assertTrue(decoded.hidden);
            assertFalse(decoded.stopped);
            assertNull(parcel.readParcelable(SandboxPackageUserState.class.getClassLoader()));
            assertEquals(812, parcel.readInt());
        } finally {
            parcel.recycle();
        }
    }

    @Test public void readsCurrentNestedIntentInfo() {
        Parcel parcel = Parcel.obtain();
        try {
            parcel.writeString(SandboxPackage.ActivityIntentInfo.class.getName());
            parcel.writeParcelable(null, 0);
            parcel.writeByte((byte) 1);
            parcel.writeInt(42);
            parcel.writeString("fixture");
            parcel.writeInt(1);
            parcel.writeInt(2);
            parcel.writeInt(3);
            parcel.writeInt(999);
            parcel.setDataPosition(0);
            SandboxPackage.IntentInfo info = parcel.readParcelable(SandboxPackage.IntentInfo.class.getClassLoader());
            assertTrue(info.hasDefault);
            assertEquals(42, info.labelRes);
            assertEquals("fixture", info.nonLocalizedLabel);
            assertEquals(999, parcel.readInt());
        } finally {
            parcel.recycle();
        }
    }

    @Test public void readsCurrentAccountsMap() {
        Parcel parcel = Parcel.obtain();
        try {
            SandboxUserAccounts original = new SandboxUserAccounts();
            original.userId = 7;
            original.addAccount(new Account("fixture", "pcp.test")).password = "test";
            HashMap<Integer, SandboxUserAccounts> map = new HashMap<>();
            map.put(7, original);
            parcel.writeMap(map);
            parcel.setDataPosition(0);
            HashMap<Integer, SandboxUserAccounts> decoded =
                    parcel.readHashMap(SandboxUserAccounts.class.getClassLoader());
            SandboxUserAccounts accounts = decoded.get(7);
            assertEquals(7, accounts.userId);
            assertEquals("fixture", accounts.accounts.get(0).account.name);
            assertEquals("test", accounts.accounts.get(0).password);
        } finally {
            parcel.recycle();
        }
    }

}
