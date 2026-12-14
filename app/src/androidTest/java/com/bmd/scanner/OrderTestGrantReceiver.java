package com.bmd.scanner;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.DocumentsContract;

/** Test-package bootstrap: grant only the synthetic folder, using the provider owner's UID. */
public class OrderTestGrantReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        context.getContentResolver().call(Uri.parse("content://com.bmd.scanner.test.orders"), "fail-next", null, null);
        String testPackage=context.getPackageName();
        if(!testPackage.endsWith(".test"))return;
        context.grantUriPermission(testPackage.substring(0,testPackage.length()-5), DocumentsContract.buildTreeDocumentUri("com.bmd.scanner.test.orders", "root"),
                Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
    }
}
