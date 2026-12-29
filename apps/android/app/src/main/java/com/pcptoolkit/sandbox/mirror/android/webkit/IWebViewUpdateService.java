package com.pcptoolkit.sandbox.mirror.android.webkit;


import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorMethod;

@MirrorClassName("android.webkit.IWebViewUpdateService")
public interface IWebViewUpdateService {
    @MirrorMethod
    String getCurrentWebViewPackageName();

    @MirrorMethod
    Object waitForAndGetProvider();
}
