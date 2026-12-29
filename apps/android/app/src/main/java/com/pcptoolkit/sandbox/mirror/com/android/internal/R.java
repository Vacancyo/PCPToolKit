package com.pcptoolkit.sandbox.mirror.com.android.internal;


import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticField;

@MirrorClassName("com.android.internal.R")
public interface R {
    @MirrorClassName("com.android.internal.R$styleable")
    interface styleable {
        @MirrorStaticField
        int[] AccountAuthenticator();

        @MirrorStaticField
        int AccountAuthenticator_accountPreferences();

        @MirrorStaticField
        int AccountAuthenticator_accountType();

        @MirrorStaticField
        int AccountAuthenticator_customTokens();

        @MirrorStaticField
        int AccountAuthenticator_icon();

        @MirrorStaticField
        int AccountAuthenticator_label();

        @MirrorStaticField
        int AccountAuthenticator_smallIcon();

        @MirrorStaticField
        Object SyncAdapter();

        @MirrorStaticField
        int SyncAdapter_accountType();

        @MirrorStaticField
        int SyncAdapter_allowParallelSyncs();

        @MirrorStaticField
        int SyncAdapter_contentAuthority();

        @MirrorStaticField
        int SyncAdapter_isAlwaysSyncable();

        @MirrorStaticField
        int SyncAdapter_settingsActivity();

        @MirrorStaticField
        int SyncAdapter_supportsUploading();

        @MirrorStaticField
        int SyncAdapter_userVisible();

        @MirrorStaticField
        Object View();

        @MirrorStaticField
        int View_background();

        @MirrorStaticField
        int[] Window();

        @MirrorStaticField
        int Window_windowBackground();

        @MirrorStaticField
        int Window_windowDisablePreview();

        @MirrorStaticField
        int Window_windowFullscreen();

        @MirrorStaticField
        int Window_windowIsFloating();

        @MirrorStaticField
        int Window_windowIsTranslucent();

        @MirrorStaticField
        int Window_windowShowWallpaper();
    }

    @MirrorClassName("com.android.internal.R$drawable")
    interface drawable {
        @MirrorStaticField
        int popup_bottom_bright();

        @MirrorStaticField
        int popup_bottom_dark();

        @MirrorStaticField
        int popup_bottom_medium();

        @MirrorStaticField
        int popup_center_bright();

        @MirrorStaticField
        int popup_center_dark();

        @MirrorStaticField
        int popup_full_bright();

        @MirrorStaticField
        int popup_full_dark();

        @MirrorStaticField
        int popup_top_bright();

        @MirrorStaticField
        int popup_top_dark();
    }

    @MirrorClassName("com.android.internal.R$layout")
    interface layout {
        @MirrorStaticField
        int resolver_list();
    }

    @MirrorClassName("com.android.internal.R$id")
    interface id {
        @MirrorStaticField
        int alertTitle();

        @MirrorStaticField
        int button1();

        @MirrorStaticField
        int button2();

        @MirrorStaticField
        int button3();

        @MirrorStaticField
        int buttonPanel();

        @MirrorStaticField
        int contentPanel();

        @MirrorStaticField
        int custom();

        @MirrorStaticField
        int customPanel();

        @MirrorStaticField
        int icon();

        @MirrorStaticField
        int leftSpacer();

        @MirrorStaticField
        int message();

        @MirrorStaticField
        int resolver_list();

        @MirrorStaticField
        int rightSpacer();

        @MirrorStaticField
        int scrollView();

        @MirrorStaticField
        int text1();

        @MirrorStaticField
        int text2();

        @MirrorStaticField
        int titleDivider();

        @MirrorStaticField
        int titleDividerTop();

        @MirrorStaticField
        int title_template();

        @MirrorStaticField
        int topPanel();
    }
}
