package com.pcptoolkit.sandbox.core.system.accounts;

import android.accounts.Account;
import android.os.Parcel;
import android.os.Parcelable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;


public class SandboxUserAccounts implements Parcelable {
    public final Object lock = new Object();

    public int userId;
    public List<SandboxAccount> accounts = new ArrayList<>();


    public Account[] toAccounts() {
        List<Account> local = new ArrayList<>();
        for (SandboxAccount account : accounts) {
            local.add(account.account);
        }
        return local.toArray(new Account[]{});
    }

    public SandboxAccount addAccount(Account account) {
        SandboxAccount bAccount = new SandboxAccount();
        bAccount.account = account;
        accounts.add(bAccount);
        return bAccount;
    }

    public SandboxAccount getAccount(Account account) {
        for (SandboxAccount bAccount : accounts) {
            if (bAccount.isMatch(account))
                return bAccount;
        }
        return null;
    }

    public boolean delAccount(Account account) {
        SandboxAccount bAccount = getAccount(account);
        return accounts.remove(bAccount);
    }


    public Map<String, Integer> getVisibility(Account account) {
        SandboxAccount bAccount = getAccount(account);
        if (bAccount == null)
            return new HashMap<>();
        return bAccount.visibility;
    }

    public Map<String, String> getAccountUserData(Account account) {
        SandboxAccount bAccount = getAccount(account);
        if (bAccount == null)
            return new HashMap<>();
        return bAccount.accountUserData;
    }

    public Map<String, String> getAuthToken(Account account) {
        SandboxAccount bAccount = getAccount(account);
        if (bAccount == null)
            return new HashMap<>();
        return bAccount.authTokens;
    }

    public Account[] getAccountsByType(String type) {
        List<Account> local = new ArrayList<>();
        for (SandboxAccount account : accounts) {
            if (account.account.type.equals(type)) {
                local.add(account.account);
            }
        }
        return local.toArray(new Account[]{});
    }

    public void updateLastAuthenticatedTime(Account account) {
        SandboxAccount bAccount = getAccount(account);
        if (bAccount != null) {
            bAccount.updateLastAuthenticatedTime = System.currentTimeMillis();
        }
    }

    public long findAccountLastAuthenticatedTime(Account account) {
        SandboxAccount bAccount = getAccount(account);
        if (bAccount != null) {
            return bAccount.updateLastAuthenticatedTime;
        }
        return -1;
    }


    @Override
    public int describeContents() {
        return 0;
    }

    @Override
    public void writeToParcel(Parcel dest, int flags) {
        dest.writeInt(this.userId);
        dest.writeTypedList(this.accounts);
    }

    public void readFromParcel(Parcel source) {
        this.userId = source.readInt();
        this.accounts = source.createTypedArrayList(SandboxAccount.CREATOR);
    }

    public SandboxUserAccounts() {
    }

    protected SandboxUserAccounts(Parcel in) {
        this.userId = in.readInt();
        this.accounts = in.createTypedArrayList(SandboxAccount.CREATOR);
    }

    public static final Creator<SandboxUserAccounts> CREATOR = new Creator<SandboxUserAccounts>() {
        @Override
        public SandboxUserAccounts createFromParcel(Parcel source) {
            return new SandboxUserAccounts(source);
        }

        @Override
        public SandboxUserAccounts[] newArray(int size) {
            return new SandboxUserAccounts[size];
        }
    };
}
