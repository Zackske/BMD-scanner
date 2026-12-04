package com.bmd.scanner;

import android.app.Activity;
import android.net.Uri;
import androidx.browser.customtabs.*;

/** Browser-managed chat sheet: no embedded credentials, injected scripts or customer data. */
final class ChatGPTWindow {
    static CustomTabsIntent create(Activity activity){
        ThemeSkin skin=ThemeSkin.active;
        CustomTabsIntent tab=new CustomTabsIntent.Builder()
            .setColorScheme(CustomTabsIntent.COLOR_SCHEME_DARK)
            .setDefaultColorSchemeParams(new CustomTabColorSchemeParams.Builder().setToolbarColor(skin.background).setNavigationBarColor(skin.background).setSecondaryToolbarColor(skin.top).build())
            .setInitialActivityHeightPx(Math.round(activity.getResources().getDisplayMetrics().heightPixels*.84f),CustomTabsIntent.ACTIVITY_HEIGHT_ADJUSTABLE)
            .setToolbarCornerRadiusDp(16).setShowTitle(true).setShareState(CustomTabsIntent.SHARE_STATE_OFF)
            .setStartAnimations(activity,R.anim.chatgpt_enter,R.anim.chatgpt_hold)
            .setExitAnimations(activity,R.anim.chatgpt_hold,R.anim.chatgpt_exit).build();
        String browser=CustomTabsClient.getPackageName(activity,null);if(browser!=null)tab.intent.setPackage(browser);
        return tab;
    }
    static void open(Activity activity){create(activity).launchUrl(activity,Uri.parse("https://chatgpt.com/"));}
    private ChatGPTWindow(){}
}

