package com.pcptoolkit.sandbox.framework.service.context;

import android.os.IInterface;

import java.lang.reflect.Method;

import com.pcptoolkit.sandbox.mirror.android.content.MirrorAttributionSource;
import com.pcptoolkit.sandbox.SandboxEngine;
import com.pcptoolkit.sandbox.app.SandboxActivityThread;
import com.pcptoolkit.sandbox.framework.hook.ClassInvocationStub;
import com.pcptoolkit.sandbox.compat.android.ContextCompat;


public class SystemProviderStub extends ClassInvocationStub implements SandboxContentProvider {
    private IInterface mBase;
    private String mAppPkg;

    @Override
    public IInterface wrapper(IInterface contentProviderProxy, String appPkg) {
        mBase = contentProviderProxy;
        mAppPkg = appPkg;
        injectHook();
        return (IInterface) getProxyInvocation();
    }

    @Override
    protected Object getWho() {
        return mBase;
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {

    }

    @Override
    protected void onBindMethod() {

    }

    @Override
    public boolean isBadEnv() {
        return false;
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        if ("asBinder".equals(method.getName())) {
            return method.invoke(mBase, args);
        }
        
        String methodName = method.getName();
        
        
        
        if ("call".equals(methodName)) {
            
            if (args != null) {
                Class<?> attributionSourceClass = MirrorAttributionSource.getRealClass();
                for (int i = 0; i < args.length; i++) {
                    Object arg = args[i];
                    
                    if (arg != null && attributionSourceClass != null && 
                            arg.getClass().getName().equals(attributionSourceClass.getName())) {
                        int uid = SandboxActivityThread.getUid();
                        if (uid <= 0) {
                            uid = SandboxEngine.getHostUid();
                        }
                        String pkg = mAppPkg != null ? mAppPkg : SandboxEngine.getHostPkg();
                        ContextCompat.fixAttributionSourceState(arg, pkg, uid);
                    }
                }
            }
            return method.invoke(mBase, args);
        }
        
        
        if (args != null && args.length > 0) {
            Object arg = args[0];
            if (arg instanceof String) {
                String authority = (String) arg;
                
                if (!isSystemProviderAuthority(authority)) {
                    args[0] = SandboxEngine.getHostPkg();
                }
            } else if (arg != null) {
                Class<?> attrSourceClass = MirrorAttributionSource.getRealClass();
                
                if (attrSourceClass != null && arg.getClass().getName().equals(attrSourceClass.getName())) {
                    int uid = SandboxActivityThread.getUid();
                    if (uid <= 0) {
                        uid = SandboxEngine.getHostUid();
                    }
                    String pkg = mAppPkg != null ? mAppPkg : SandboxEngine.getHostPkg();
                    ContextCompat.fixAttributionSourceState(arg, pkg, uid);
                }
            }
        }
        return method.invoke(mBase, args);
    }

    private boolean isSystemProviderAuthority(String authority) {
        if (authority == null) return false;
        
        return authority.equals("settings") || 
               authority.equals("media") || 
               authority.equals("downloads") || 
               authority.equals("contacts") || 
               authority.equals("call_log") || 
               authority.equals("telephony") || 
               authority.equals("calendar") || 
               authority.equals("browser") || 
               authority.equals("user_dictionary") || 
               authority.equals("applications") ||
               authority.startsWith("com.android.") ||
               authority.startsWith("android.");
    }
}
