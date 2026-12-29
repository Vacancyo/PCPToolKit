package com.pcptoolkit.sandbox.framework.service.context;

import android.os.IInterface;


public interface SandboxContentProvider {
    IInterface wrapper(final IInterface contentProviderProxy, final String appPkg);
}
