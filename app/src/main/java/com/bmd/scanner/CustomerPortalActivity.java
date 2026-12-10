package com.bmd.scanner;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Bundle;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import org.json.JSONObject;
import org.json.JSONArray;
import java.io.ByteArrayOutputStream;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** The approved customer design, with offline artwork and a privately imported customer register. */
public class CustomerPortalActivity extends AppCompatActivity {
    WebView portal;
    private MenuHeader menuHeader;
    private volatile String rememberedState="{}";
    private String language;
    private String brand;
    private String portalTitle;
    private String profileTitle;
    private String deliveryProfileTitle;
    private int loadGeneration;
    private CustomerRegister register;
    private final ExecutorService imports=Executors.newSingleThreadExecutor();
    private final ActivityResultLauncher<String[]> picker=registerForActivityResult(new ActivityResultContracts.OpenDocument(),uri->{if(uri!=null)importCustomers(uri);});

    @SuppressLint("SetJavaScriptEnabled")
    @Override public void onCreate(Bundle saved){
        ThemeSkin.prepare(this);super.onCreate(saved);
        WindowCompat.setDecorFitsSystemWindows(getWindow(),false);ThemeSkin.window(this);
        language=getIntent().getStringExtra("language");
        if(!Arrays.asList(MainActivity.LANGS).contains(language))language="nl";
        if(saved!=null)rememberedState=saved.getString("customer-portal-state","{}");
        Configuration config=new Configuration(getResources().getConfiguration());
        config.setLocale(Locale.forLanguageTag(language));Context words=createConfigurationContext(config);LocaleUi.apply(this,language);
        brand=words.getString(R.string.ui_short_name);
        portalTitle=words.getString(R.string.ui_portal);
        profileTitle=words.getString(R.string.ui_customer_profile);
        deliveryProfileTitle=words.getString(R.string.ui_delivery_profile);
        try{register=new CustomerRegister(this,new JSONObject(readAsset("customer-portal/maps.json")).getJSONObject("countries"));}
        catch(Exception failure){throw new IllegalStateException("Missing offline country artwork",failure);}

        FrameLayout shell=new FrameLayout(this);shell.setBackgroundColor(ThemeSkin.active.background);
        portal=new WebView(this);portal.setTag("customer-portal");portal.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        // Let WebView composite and scroll with the window's GPU acceleration.
        // A software layer rasterizes the whole portal on the UI thread.
        portal.setLayerType(View.LAYER_TYPE_NONE,null);
        WebSettings settings=portal.getSettings();settings.setJavaScriptEnabled(true);
        settings.setAllowFileAccess(false);settings.setAllowContentAccess(false);
        settings.setBlockNetworkLoads(true);settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);settings.setSupportMultipleWindows(false);
        settings.setBuiltInZoomControls(false);settings.setDisplayZoomControls(false);
        // The tile fitter adjusts the measured text without changing registered names.
        settings.setTextZoom(Math.round(getResources().getConfiguration().fontScale*100));
        portal.addJavascriptInterface(new SessionBridge(),"BmdPortalSession");
        portal.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request){return true;}
            @Override public boolean shouldOverrideUrlLoading(WebView view,String url){return true;}
            @Override public WebResourceResponse shouldInterceptRequest(WebView view,WebResourceRequest request){return bundledResource(request.getUrl());}
        });
        shell.addView(new UiArt.Backdrop(this).withoutBottomRibbon(),new FrameLayout.LayoutParams(-1,-1));
        LinearLayout contents=new LinearLayout(this);contents.setOrientation(LinearLayout.VERTICAL);
        menuHeader=new MenuHeader(this,"portal",portalTitle,words.getString(R.string.ui_back),()->getOnBackPressedDispatcher().onBackPressed());
        menuHeader.setPadding(dp(16),dp(8),dp(16),0);menuHeader.findViewWithTag("menu-back").setTag("customer-portal-back");
        contents.addView(menuHeader,new LinearLayout.LayoutParams(-1,-2));
        contents.addView(portal,new LinearLayout.LayoutParams(-1,0,1));
        shell.addView(contents,new FrameLayout.LayoutParams(-1,-1));
        ViewCompat.setOnApplyWindowInsetsListener(shell,(view,insets)->{
            androidx.core.graphics.Insets safe=insets.getInsets(WindowInsetsCompat.Type.systemBars()|WindowInsetsCompat.Type.displayCutout());
            view.setPadding(safe.left,safe.top,safe.right,safe.bottom);return WindowInsetsCompat.CONSUMED;
        });
        setContentView(shell);ViewCompat.requestApplyInsets(shell);
        getOnBackPressedDispatcher().addCallback(this,new OnBackPressedCallback(true){
            @Override public void handleOnBackPressed(){
                portal.evaluateJavascript("Boolean(window.BmdCustomerPortal&&window.BmdCustomerPortal.back())",handled->{if(!"true".equals(handled))finish();});
            }
        });
        loadPortal();
    }
    private void loadPortal(){
        final int generation=++loadGeneration;
        final String savedState=rememberedState,theme=ThemeSkin.active.id;
        imports.execute(()->{try{
            JSONObject state=new JSONObject(savedState);
            state.put("theme",theme);state.put("language",language);state.put("brand",brand);
            JSONObject art=new JSONObject(readAsset("customer-portal/art.json"));art.put("maps",new JSONObject(readAsset("customer-portal/maps.json")));
            JSONArray customers;
            try{customers=register.read();}catch(Exception invalidPrivateFile){customers=new JSONArray();}
            JSONObject documentSearch=new JSONObject(),documentPreviews=new JSONObject();
            try{
                java.util.List<JSONObject> orders=ArchivedOrderHistory.list(this);
                documentSearch=ArchivedOrderHistory.documentSearch(orders);
                documentPreviews=ArchivedOrderHistory.documentPreviews(orders,customers);
                appendLocalHistory(documentPreviews,customers);
            }
            catch(Exception unavailableArchive){android.util.Log.w("CustomerPortal","Order archive search unavailable",unavailableArchive);}
            String html=readAsset("customer_portal.html")
                .replace("/*BMD_NATIVE_STATE*/null",state.toString().replace("<","\\u003c"))
                .replace("/*BMD_CUSTOMER_DATA*/[]",customers.toString().replace("<","\\u003c"))
                .replace("/*BMD_ORDER_SEARCH*/{}",documentSearch.toString().replace("<","\\u003c"))
                .replace("/*BMD_ORDER_PREVIEWS*/{}",documentPreviews.toString().replace("<","\\u003c"))
                .replace("/*BMD_PORTAL_ASSETS*/{}",art.toString().replace("<","\\u003c"));
            runOnUiThread(()->{if(!isFinishing()&&!isDestroyed()&&portal!=null&&generation==loadGeneration)
                portal.loadDataWithBaseURL("https://bmd.invalid/customer-portal/",html,"text/html","UTF-8",null);});
        }catch(Exception failure){runOnUiThread(()->{if(!isFinishing()&&!isDestroyed()&&generation==loadGeneration)
            throw new IllegalStateException("Offline portal artwork could not be read",failure);});}});
    }
    private void appendLocalHistory(JSONObject previews,JSONArray customers)throws Exception{
        for(OrderDossier item:OrderDossier.list(this,null)){
            JSONObject data=item.data;
            if(!item.inHistory()||data.has("mergedInto"))continue;
            JSONObject customer=CustomerIdentity.owner(customers,data.optString("customerId"));
            if(customer==null)continue;
            String profileId=data.optString("deliveryProfileId");
            try{CustomerIdentity.profile(customer,profileId);}catch(IllegalArgumentException obsolete){continue;}
            String key=customer.getString("id")+"/"+profileId;
            JSONArray rows=previews.optJSONArray(key);
            if(rows==null){rows=new JSONArray();previews.put(key,rows);}
            String date=item.displayDate();
            String caption=java.time.LocalDate.parse(date).format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy"))
                    +" · "+data.optString("reference");
            rows.put(new JSONArray().put(caption).put(new JSONArray()).put(new JSONArray()).put(data.getString("id")).put(date));
        }
    }

    void importCustomers(Uri uri){
        imports.execute(()->{
            boolean success=false;
            try(InputStream source=getContentResolver().openInputStream(uri)){
                if(source==null)throw new IllegalArgumentException("No document");
                java.io.BufferedInputStream input=new java.io.BufferedInputStream(source);
                input.mark(2);boolean zip=input.read()==80&&input.read()==75;input.reset();
                if(zip)ArchivedOrderHistory.installBundle(this,input,register);
                else{
                    if(ArchivedOrderHistory.bundle(this).isFile())throw new IllegalArgumentException("Use the combined ZIP");
                    register.importText(CustomerRegister.readText(input));
                }
                success=true;
            }catch(Exception invalidImport){/* Keep the previous register and show translated feedback. */}
            final boolean imported=success;
            runOnUiThread(()->{if(isFinishing()||isDestroyed()||portal==null)return;
                if(imported){rememberedState="{}";loadPortal();}
                else portal.evaluateJavascript("window.BmdCustomerPortal&&window.BmdCustomerPortal.importError()",null);
            });
        });
    }

    public final class SessionBridge {
        @JavascriptInterface public void orderHistory(String customerId){orderHistoryForProfile(customerId,"");}
        @JavascriptInterface public void orderHistoryForProfile(String customerId,String deliveryId){
            openArchive(customerId,deliveryId,null);
        }
        @JavascriptInterface public void openArchivedOrder(String customerId,String deliveryId,String archiveId){
            if(archiveId==null||!archiveId.matches("[0-9a-f-]{36}"))return;
            openArchive(customerId,deliveryId,archiveId);
        }
        private void openArchive(String customerId,String deliveryId,String archiveId){
            if(customerId==null||!customerId.matches("[A-Za-z0-9_-]{1,100}")||deliveryId==null||!deliveryId.matches("[A-Za-z0-9_-]{0,100}"))return;
            imports.execute(()->{try{
                JSONObject owner=CustomerIdentity.owner(register.read(),customerId);
                if(owner==null)return;
                CustomerIdentity.profile(owner,deliveryId);
                android.content.Intent intent=new android.content.Intent(CustomerPortalActivity.this,OrderWorkflowActivity.class)
                        .putExtra("language",language).putExtra("customerId",owner.getString("id")).putExtra("deliveryProfileId",deliveryId);
                if(archiveId!=null)intent.putExtra("archiveId",archiveId);
                runOnUiThread(()->{if(!isFinishing()&&!isDestroyed())startActivity(intent);});
            }catch(Exception ignored){}});
        }
        @JavascriptInterface public void updateHeader(boolean profile,boolean deliveryProfiles,String text){
            if(text==null||text.length()>160)return;
            runOnUiThread(()->{
                if(isFinishing()||isDestroyed()||menuHeader==null)return;
                String caption=profile?profileTitle:deliveryProfiles?deliveryProfileTitle:portalTitle;
                if(!caption.contentEquals(menuHeader.title.getText()))menuHeader.title.setText(caption);
                menuHeader.setSubtitle(text);
            });
        }
        @JavascriptInterface public void importCustomers(){runOnUiThread(()->{if(!isFinishing()&&!isDestroyed())picker.launch(new String[]{"*/*"});});}
        @JavascriptInterface public void remember(String state){
            if(state==null||state.length()>4096)return;
            try{JSONObject parsed=new JSONObject(state);if(parsed.has("page"))rememberedState=parsed.toString();}catch(Exception ignored){/* Ignore malformed navigation state. */}
        }
    }
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private WebResourceResponse bundledResource(Uri uri){
        String path=uri.getPath();
        if("https".equals(uri.getScheme())&&"bmd.invalid".equals(uri.getHost())&&path!=null&&!path.contains("..")&&!path.contains("\\")&&(path.startsWith("/assets/customer-portal/images/")||path.equals("/assets/fonts/nunito_regular.ttf"))){
            try{String mime=path.endsWith(".svg")?"image/svg+xml":path.endsWith(".webp")?"image/webp":path.endsWith(".png")?"image/png":"font/ttf";return new WebResourceResponse(mime,null,getAssets().open(path.substring("/assets/".length())));}catch(Exception ignored){/* A missing bundled image must not fall back to the network. */}
        }
        return new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));
    }
    private String readAsset(String name)throws Exception{
        try(InputStream in=getAssets().open(name);ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buffer=new byte[8192];int count;while((count=in.read(buffer))!=-1)out.write(buffer,0,count);
            return new String(out.toByteArray(),StandardCharsets.UTF_8);
        }
    }
    @Override protected void onSaveInstanceState(Bundle out){out.putString("customer-portal-state",rememberedState);super.onSaveInstanceState(out);}
    @Override protected void onDestroy(){
        imports.shutdown();
        if(portal!=null){portal.removeJavascriptInterface("BmdPortalSession");portal.stopLoading();if(portal.getParent() instanceof ViewGroup)((ViewGroup)portal.getParent()).removeView(portal);portal.destroy();portal=null;}
        super.onDestroy();
    }
}
