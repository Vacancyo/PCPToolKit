package com.pcptoolkit.sandbox.mirror.android.webkit;


import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticField;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.webkit.WebViewFactory")
public interface WebViewFactory {
    @MirrorStaticField
    Boolean sWebViewSupported();

    @MirrorStaticMethod
    Object getUpdateService();
}
