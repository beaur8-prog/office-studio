package io.officestudio.shell;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import android.print.*;
import android.provider.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import androidx.core.content.FileProvider;
import androidx.core.view.*;
import androidx.core.graphics.Insets;
import androidx.webkit.*;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

/** Offline packaged editor. Only the main, app-owned HTTPS origin can use file services. */
public class MainActivity extends Activity {
    static final String ORIGIN = "https://appassets.androidplatform.net";
    static final int OPEN = 2101, SAVE = 2102, CHOOSE = 2103, SHARE = 2104;
    static final long LIMIT = 128L * 1024 * 1024;
    WebView web;
    SheetPrintAdapter sheetPrintAdapter;
    PrintJob sheetPrintJob;
    FrameLayout root;
    final ExecutorService io = Executors.newSingleThreadExecutor();
    final Map<String, ImportFile> imports = new ConcurrentHashMap<>();
    Transfer transfer;
    Pending pending;
    SlidePrintSession slidePrint;
    WordPrintSession wordPrint;
    ValueCallback<Uri[]> chooser;
    Uri incoming;
    boolean ready, destroyed, immersive, wordPrintKeyDown;
    boolean slideBackKeyDown;
    boolean sheetViewer, sheetBackKeyDown;
    boolean sheetTrackpadActive;
    double sheetTrackpadScale=1;
    int slideNavigationGeneration;
    Insets slideSafeInsets = Insets.NONE;
    String insetStyle;
    Integer orientationBefore;
    int hiddenSystemBarTypes;
    Insets sheetBarInsets = Insets.NONE, sheetCutoutInsets = Insets.NONE;
    JSONArray sheetCutoutRects = new JSONArray();
    String sheetInsetScript;
    View fullscreen;
    WebChromeClient.CustomViewCallback fullscreenCallback;
    String lastCutoutCss="";
    String shareAction;
    BroadcastReceiver shareReceiver;
    static class Pending { String id, method, transferToken; JavaScriptReplyProxy reply; File file; Pending(String i, String m, JavaScriptReplyProxy r, File f) { id=i;method=m;reply=r;file=f; } }
    static class Transfer { String token; File file; OutputStream out; long size, written; String mime; }
    static class ImportFile { File file; String name,mime; long size; }
    interface Job { void run() throws Exception; }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        if (BuildConfig.STUDIO.equals("slide") || BuildConfig.STUDIO.equals("sheet")) {
            Window window = getWindow();
            WindowManager.LayoutParams attributes = window.getAttributes();
            attributes.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= 30
                ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            window.setAttributes(attributes);
            window.setStatusBarColor(android.graphics.Color.TRANSPARENT);
            window.setNavigationBarColor(android.graphics.Color.TRANSPARENT);
            window.setStatusBarContrastEnforced(false);
            window.setNavigationBarContrastEnforced(false);
        }
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        root=new FrameLayout(this);web=new WebView(this){
            @Override public boolean onTouchEvent(MotionEvent event){
                if(forwardSheetPinch(event))return true;
                return super.onTouchEvent(event);
            }
            @Override public boolean onGenericMotionEvent(MotionEvent event){
                if(forwardSheetPinch(event))return true;
                if(forwardSheetWheel(event))return true;
                return super.onGenericMotionEvent(event);
            }
            @Override public boolean onKeyPreIme(int keyCode,KeyEvent event){
                if(handleSlideNavigationKey(event))return true;
                if(handleWordEscape(event))return true;
                if(BuildConfig.STUDIO.equals("sheet")&&sheetKey(event,true))return true;
                return super.onKeyPreIme(keyCode,event);
            }
        };root.addView(web,new FrameLayout.LayoutParams(-1,-1));setContentView(root);
        if(BuildConfig.STUDIO.equals("word"))web.setOnGenericMotionListener((view,event)->relayWordWheel(event));
        ViewCompat.setOnApplyWindowInsetsListener(root,(v,insets)->{
            Insets keyboard = insets.getInsets(WindowInsetsCompat.Type.ime());
            if (BuildConfig.STUDIO.equals("slide")) {
                // The WebView fills the window, including the camera cutout.
                // Only controls receive safe insets through CSS. Padding the
                // native parent would leave a light strip beside a landscape show.
                // Status icons are hidden throughout Slide, not just in shows.
                // A transient status-bar swipe must not reserve that row again.
                // Keep camera, desktop caption and visible navigation protection.
                slideSafeInsets = insets.getInsets(WindowInsetsCompat.Type.navigationBars() | WindowInsetsCompat.Type.captionBar() | WindowInsetsCompat.Type.displayCutout());
                v.setPadding(0, 0, 0, keyboard.bottom);
                publishSlideInsets(false);
                return WindowInsetsCompat.CONSUMED;
            }
            if (BuildConfig.STUDIO.equals("sheet")) {
                // Expand the WebView through camera/system-bar areas. Only IME
                // resizes the native viewport; controls receive cutout metadata.
                v.setPadding(0, 0, 0, keyboard.bottom);
                sheetBarInsets = insets.getInsets(WindowInsetsCompat.Type.systemBars() & ~hiddenSystemBarTypes);
                sheetCutoutInsets = insets.getInsets(WindowInsetsCompat.Type.displayCutout());
                sheetCutoutRects = new JSONArray();
                DisplayCutoutCompat cutout = insets.getDisplayCutout();
                float density = getResources().getDisplayMetrics().density;
                if (cutout != null) for (android.graphics.Rect r : cutout.getBoundingRects())
                    sheetCutoutRects.put(obj("left",r.left/density,"top",r.top/density,"right",r.right/density,"bottom",r.bottom/density));
                publishSheetInsets(false);
                return WindowInsetsCompat.CONSUMED;
            }
            if(BuildConfig.STUDIO.equals("word")){
                Insets b=insets.getInsets((immersive?0:WindowInsetsCompat.Type.systemBars())|WindowInsetsCompat.Type.displayCutout());boolean edge=immersive;
                v.setPadding(edge?0:b.left,edge?0:b.top,edge?0:b.right,Math.max(edge?0:b.bottom,keyboard.bottom));
                publishWordCutout(edge?insets.getInsets(WindowInsetsCompat.Type.displayCutout()):Insets.NONE);return insets;
            }
            Insets b=insets.getInsets((WindowInsetsCompat.Type.systemBars()&~hiddenSystemBarTypes)|WindowInsetsCompat.Type.displayCutout());
            v.setPadding(b.left,b.top,b.right,Math.max(b.bottom,keyboard.bottom));
            return insets;
        });
        if(BuildConfig.STUDIO.equals("word")){
            root.setBackgroundColor(0xff14161b);
            WindowManager.LayoutParams attributes=getWindow().getAttributes();
            attributes.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(attributes);
            WindowInsetsControllerCompat bars=WindowCompat.getInsetsController(getWindow(),getWindow().getDecorView());
            bars.setAppearanceLightStatusBars(false);bars.setAppearanceLightNavigationBars(false);
        }
        if(Build.VERSION.SDK_INT>=33)getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,this::onBackPressed);
        shareAction=getPackageName()+".SHARE_TARGET."+UUID.randomUUID();
        shareReceiver=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){if(shareAction.equals(i.getAction())&&pending!=null&&pending.method.equals("share")&&Objects.equals(pending.transferToken,i.getStringExtra("transferToken"))){Pending p=pending;pending=null;success(p.id,p.reply,obj("completed",true));}}};
        if(Build.VERSION.SDK_INT>=33)registerReceiver(shareReceiver,new IntentFilter(shareAction),Context.RECEIVER_NOT_EXPORTED);else registerReceiver(shareReceiver,new IntentFilter(shareAction));
        WebView.setWebContentsDebuggingEnabled(false);
        WebSettings settings=web.getSettings();settings.setJavaScriptEnabled(true);settings.setDomStorageEnabled(true);settings.setAllowFileAccess(false);settings.setAllowContentAccess(true);settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);settings.setMediaPlaybackRequiresUserGesture(true);settings.setSupportMultipleWindows(false);settings.setTextZoom(100);
        web.setBackgroundColor(BuildConfig.STUDIO.equals("sheet")?0xff252525:0xfff5f7fb);
        if(!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)){showWebViewUpdate();return;}
        try {android.content.pm.PackageInfo w=WebView.getCurrentWebViewPackage();if(w!=null&&Integer.parseInt(w.versionName.split("\\.")[0])<120){showWebViewUpdate();return;}}catch(Exception ignored){}
        WebViewCompat.addWebMessageListener(web,"OfficeNative",Collections.singleton(ORIGIN),(view,message,origin,main,reply)->{
            if(!main||!"https".equals(origin.getScheme())||!"appassets.androidplatform.net".equals(origin.getHost())||(origin.getPort()!=-1&&origin.getPort()!=443))return;
            try{JSONObject req=new JSONObject(message.getData());String id=req.getString("id");if(id.length()>100)throw new IOException("Invalid request");try{handle(req,id,reply);}catch(Exception e){failure(id,reply,e);}}catch(Exception e){/* Malformed messages never gain file access. */}
        });
        web.setWebViewClient(new WebViewClient(){
            @Override public WebResourceResponse shouldInterceptRequest(WebView view,WebResourceRequest req){
                Uri u=req.getUrl();if(ORIGIN.equals(u.getScheme()+"://"+u.getHost())&&u.getPath()!=null&&u.getPath().startsWith("/assets/")){
                    try{String name=u.getPath().substring(8);if(name.contains("..")||name.contains("\\")||name.startsWith("/"))throw new IOException();String mime=assetMime(name);WebResourceResponse response=new WebResourceResponse(mime,"UTF-8",getAssets().open(name));response.setResponseHeaders(Collections.singletonMap("Cache-Control","no-store"));return response;}catch(IOException e){return blocked(404);}
                }
                if("data".equals(u.getScheme())||"blob".equals(u.getScheme()))return null;
                return blocked(403);
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest req){
                Uri u=req.getUrl();if(ORIGIN.equals(u.getScheme()+"://"+u.getHost()))return false;
                if(req.isForMainFrame()&&req.hasGesture()&&(u.getScheme().equals("https")||u.getScheme().equals("mailto")))try{startActivity(new Intent(Intent.ACTION_VIEW,u));}catch(Exception ignored){}
                return true;
            }
            @Override public void onPageFinished(WebView view,String url){web.evaluateJavascript("window.__studioHostConfig="+obj("studio",BuildConfig.STUDIO,"version",BuildConfig.VERSION_NAME,"tablet",getResources().getConfiguration().smallestScreenWidthDp>=600)+";window.dispatchEvent(new Event(\"studio-host-config\"));",null);publishSlideInsets(true);publishSheetInsets(true);publishSheetInput();if(BuildConfig.STUDIO.equals("word"))lastCutoutCss="";ViewCompat.requestApplyInsets(root);}
        });
        web.setWebChromeClient(new WebChromeClient(){
            @Override public boolean onShowFileChooser(WebView v,ValueCallback<Uri[]> callback,FileChooserParams params){
                if(chooser!=null||pending!=null){callback.onReceiveValue(null);return true;}chooser=callback;
                Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                try{startActivityForResult(intent,CHOOSE);}catch(Exception e){chooser=null;callback.onReceiveValue(null);}return true;
            }
            @Override public void onPermissionRequest(PermissionRequest req){req.deny();}
            @Override public boolean onJsAlert(WebView v,String u,String text,JsResult result){new AlertDialog.Builder(MainActivity.this).setMessage(text).setPositiveButton("확인",(d,w)->result.confirm()).setOnCancelListener(d->result.cancel()).show();return true;}
            @Override public boolean onJsConfirm(WebView v,String u,String text,JsResult result){new AlertDialog.Builder(MainActivity.this).setMessage(text).setPositiveButton("확인",(d,w)->result.confirm()).setNegativeButton("취소",(d,w)->result.cancel()).setOnCancelListener(d->result.cancel()).show();return true;}
            @Override public void onShowCustomView(View v,CustomViewCallback callback){if(fullscreen!=null){callback.onCustomViewHidden();return;}fullscreen=v;fullscreenCallback=callback;web.setVisibility(View.GONE);root.addView(v,new FrameLayout.LayoutParams(-1,-1));}
            @Override public void onHideCustomView(){hideFullscreen();}
        });
        if (BuildConfig.STUDIO.equals("slide")) setSlideImmersive(false);
        incoming=intentUri(getIntent());
        web.loadUrl(ORIGIN+"/assets/public/index.html");
    }
    static String assetMime(String n){String s=n.toLowerCase(Locale.ROOT);if(s.endsWith(".wasm"))return "application/wasm";if(s.endsWith(".js")||s.endsWith(".mjs"))return "application/javascript";if(s.endsWith(".html"))return "text/html";if(s.endsWith(".css"))return "text/css";if(s.endsWith(".json"))return "application/json";if(s.endsWith(".woff2"))return "font/woff2";if(s.endsWith(".ttf"))return "font/ttf";String m=MimeTypeMap.getSingleton().getMimeTypeFromExtension(MimeTypeMap.getFileExtensionFromUrl(s));return m==null?"application/octet-stream":m;}
    static WebResourceResponse blocked(int code){return new WebResourceResponse("text/plain","UTF-8",code,"Unavailable",Collections.emptyMap(),new ByteArrayInputStream(new byte[0]));}
    void showWebViewUpdate(){new AlertDialog.Builder(this).setTitle("Android System WebView 업데이트 필요").setMessage("이 앱은 최신 Android System WebView가 필요합니다. Play 스토어에서 WebView를 업데이트한 뒤 다시 실행해 주세요.").setPositiveButton("업데이트",(d,w)->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("market://details?id=com.google.android.webview")));}catch(Exception ignored){}}).setNegativeButton("닫기",(d,w)->finish()).setCancelable(false).show();}
    static JSONObject obj(Object... pairs){JSONObject j=new JSONObject();try{for(int i=0;i<pairs.length;i+=2)j.put((String)pairs[i],pairs[i+1]);}catch(JSONException e){throw new IllegalArgumentException(e);}return j;}
    void success(String id,JavaScriptReplyProxy reply,Object value){runOnUiThread(()->{if(!destroyed)try{reply.postMessage(obj("id",id,"result",value==null?JSONObject.NULL:value).toString());}catch(Exception ignored){}});}
    void failure(String id,JavaScriptReplyProxy reply,Exception e){runOnUiThread(()->{if(!destroyed)try{reply.postMessage(obj("id",id,"error",e.getMessage()==null?"파일 작업을 완료하지 못했습니다":e.getMessage()).toString());}catch(Exception ignored){}});}
    void work(String id,JavaScriptReplyProxy reply,Job job){io.execute(()->{try{job.run();}catch(Exception e){failure(id,reply,e);}});}
    void handle(JSONObject req,String id,JavaScriptReplyProxy reply)throws Exception {
        String method=req.getString("method");JSONObject p=req.optJSONObject("params");if(p==null)p=new JSONObject();final JSONObject a=p;
        switch(method){
            case "ready":ready=true;success(id,reply,obj("studio",BuildConfig.STUDIO,"version",BuildConfig.VERSION_NAME));deliverIncoming();break;
            case "open":if(pending!=null||chooser!=null)throw new IOException("다른 파일 작업이 진행 중입니다");pending=new Pending(id,"open",reply,null);try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),OPEN);}catch(Exception e){pending=null;failure(id,reply,e);}break;
            case "read":work(id,reply,()->{ImportFile f=imports.get(a.getString("token"));if(f==null)throw new IOException("파일 요청이 만료되었습니다");long offset=a.getLong("offset");if(offset<0||offset>f.size)throw new IOException("잘못된 파일 범위입니다");try(RandomAccessFile input=new RandomAccessFile(f.file,"r")){input.seek(offset);byte[] bytes=new byte[(int)Math.min(32768,f.size-offset)];input.readFully(bytes);success(id,reply,obj("chunk",android.util.Base64.encodeToString(bytes,android.util.Base64.NO_WRAP),"offset",offset,"done",offset+bytes.length==f.size));}});break;
            case "release":work(id,reply,()->{ImportFile f=imports.remove(a.getString("token"));if(f!=null)f.file.delete();success(id,reply,true);});break;
            case "begin":work(id,reply,()->{if(transfer!=null||pending!=null||chooser!=null)throw new IOException("다른 파일 작업이 진행 중입니다");long length=a.getLong("bytes");if(length<0||length>LIMIT)throw new IOException("Android 파일은 128 MiB 이하여야 합니다");Transfer t=new Transfer();t.token=UUID.randomUUID().toString();t.size=length;t.mime=mime(a.optString("mime"));File folder=new File(getCacheDir(),"exports/"+t.token);if(!folder.mkdirs())throw new IOException("임시 저장 공간을 만들지 못했습니다");t.file=new File(folder,cleanName(a.getString("name")));t.out=new FileOutputStream(t.file);transfer=t;success(id,reply,obj("token",t.token));});break;
            case "append":work(id,reply,()->{Transfer t=transfer;if(t==null||!t.token.equals(a.getString("token")))throw new IOException("저장 요청이 만료되었습니다");String encoded=a.getString("chunk");if(encoded.length()>50000||a.getLong("offset")!=t.written)throw new IOException("저장 데이터 순서가 올바르지 않습니다");byte[] bytes=android.util.Base64.decode(encoded,android.util.Base64.DEFAULT);if(t.written+bytes.length>t.size)throw new IOException("저장 파일 크기가 일치하지 않습니다");t.out.write(bytes);t.written+=bytes.length;success(id,reply,t.written);});break;
            case "save":case "share":work(id,reply,()->{Transfer t=transfer;if(t==null||!t.token.equals(a.getString("token"))||t.size!=t.written)throw new IOException("저장 파일을 완성하지 못했습니다");t.out.close();transfer=null;runOnUiThread(()->startOutput(id,reply,t,method));});break;
            case "abort":work(id,reply,()->{Transfer t=transfer;if(t!=null&&t.token.equals(a.optString("token"))){t.out.close();t.file.delete();transfer=null;}success(id,reply,true);});break;
            case "sheetViewer":if(!BuildConfig.STUDIO.equals("sheet"))throw new IOException("지원하지 않는 Android 요청입니다");sheetViewer=a.optBoolean("enabled");success(id,reply,obj("enabled",sheetViewer));break;
            case "sheetClose":if(!BuildConfig.STUDIO.equals("sheet"))throw new IOException("지원하지 않는 Android 요청입니다");if(sheetViewer){sheetEscape(null,"close-while-viewer");throw new IOException("전체화면을 끝낸 뒤 닫기를 다시 선택하세요");}success(id,reply,true);finish();break;
            case "sheetFullscreen":if(!BuildConfig.STUDIO.equals("sheet"))throw new IOException("지원하지 않는 Android 요청입니다");boolean enabled=a.optBoolean("enabled");hiddenSystemBarTypes=enabled?((a.optBoolean("hideStatusBar",true)?WindowInsetsCompat.Type.statusBars():0)|(a.optBoolean("hideNavigationBar",true)?WindowInsetsCompat.Type.navigationBars():0)):0;applySheetSystemBars();publishSheetInput();success(id,reply,obj("enabled",enabled));break;
            case "systemBars":if(BuildConfig.STUDIO.equals("slide")){setSlideImmersive(a.optBoolean("hidden"));}else if(BuildConfig.STUDIO.equals("word")){immersive=a.optBoolean("hidden");WindowInsetsControllerCompat wordBars=WindowCompat.getInsetsController(getWindow(),getWindow().getDecorView());wordBars.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);if(immersive)wordBars.hide(WindowInsetsCompat.Type.systemBars());else wordBars.show(WindowInsetsCompat.Type.systemBars());ViewCompat.requestApplyInsets(root);}else throw new IOException("지원하지 않는 Android 요청입니다");success(id,reply,true);break;
            case "orientation":if(!BuildConfig.STUDIO.equals("slide"))throw new IOException("지원하지 않는 Android 요청입니다");String direction=a.getString("orientation");if(direction.equals("unlock")){if(orientationBefore!=null){setRequestedOrientation(orientationBefore);orientationBefore=null;}}else{if(!direction.equals("landscape")&&!direction.equals("portrait"))throw new IOException("잘못된 화면 방향입니다");if(orientationBefore==null)orientationBefore=getRequestedOrientation();setRequestedOrientation(direction.equals("landscape")?android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE:android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT);}success(id,reply,true);break;
            case "clipboard":android.content.ClipboardManager clipboard=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);clipboard.setPrimaryClip(a.optString("html").isEmpty()?ClipData.newPlainText("Studio",a.optString("text")):ClipData.newHtmlText("Studio",a.optString("text"),a.optString("html")));success(id,reply,true);break;
            case "readClipboard":android.content.ClipboardManager cm=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);ClipData clip=cm.getPrimaryClip();String text=clip!=null&&clip.getItemCount()>0?clip.getItemAt(0).coerceToText(this).toString():"";if(text.length()>1024*1024)throw new IOException("클립보드 내용이 너무 큽니다");success(id,reply,text);break;
            case "close":success(id,reply,true);if(BuildConfig.STUDIO.equals("sheet")){if(BuildConfig.DEBUG)android.util.Log.d("SheetInput","Ignored unconfirmed legacy close");}else if(BuildConfig.STUDIO.equals("slide"))requestSlideBack();else finish();break;
            case "sheetPrint":startSheetPrint(id,reply,a);break;
            case "slidePrint":{
                if(!BuildConfig.STUDIO.equals("slide"))throw new IOException("지원하지 않는 Android 요청입니다");
                if(pending!=null||chooser!=null||slidePrint!=null)throw new IOException("다른 파일 작업이 진행 중입니다");
                Transfer t=transfer;
                if(t==null||!t.token.equals(a.getString("token"))||t.size!=t.written||t.size==0||!t.mime.equals("text/html"))throw new IOException("인쇄 데이터를 완성하지 못했습니다.");
                int width=a.getInt("pageWidthMils"),height=a.getInt("pageHeightMils"),count=a.getInt("pages");
                if(width<1000||height<1000||width>48000||height>48000||count<1||count>10000)throw new IOException("인쇄 용지 정보를 확인하지 못했습니다.");
                t.out.close();transfer=null;
                Pending request=new Pending(id,"slidePrint",reply,t.file);pending=request;
                slidePrint=new SlidePrintSession(this,t.file,width,height,count,io,(status,error)->{
                    if(pending==request)pending=null;slidePrint=null;
                    if(error!=null)failure(id,reply,error);else success(id,reply,obj("status",status));
                });
                slidePrint.start();break;
            }
            case "wordPrint":{
                if(!BuildConfig.STUDIO.equals("word"))throw new IOException("지원하지 않는 Android 요청입니다");
                if(pending!=null||chooser!=null||wordPrint!=null)throw new IOException("다른 파일 작업이 진행 중입니다");
                Transfer t=transfer;
                if(t==null||!t.token.equals(a.getString("token"))||t.size!=t.written||t.size==0||!t.mime.equals("text/html"))throw new IOException("인쇄 데이터를 완성하지 못했습니다.");
                int width=a.getInt("pageWidthMils"),height=a.getInt("pageHeightMils"),count=a.getInt("pages");
                if(width<1000||height<1000||width>48000||height>48000||count<1||count>10000)throw new IOException("인쇄 용지 정보를 확인하지 못했습니다.");
                t.out.close();transfer=null;
                Pending request=new Pending(id,"wordPrint",reply,t.file);pending=request;
                wordPrint=new WordPrintSession(this,t.file,width,height,count,io,(status,error)->{
                    if(pending==request)pending=null;wordPrint=null;
                    if(error!=null)failure(id,reply,error);else success(id,reply,obj("status",status));
                });
                wordPrint.start();break;
            }
            case "print":if(BuildConfig.STUDIO.equals("sheet"))throw new IOException("Sheet Studio의 인쇄 메뉴를 사용하세요");if(pending!=null)throw new IOException("다른 파일 작업이 진행 중입니다");pending=new Pending(id,"print",reply,null);PrintDocumentAdapter delegate=web.createPrintDocumentAdapter(getString(R.string.app_name));PrintDocumentAdapter adapter=new PrintDocumentAdapter(){@Override public void onStart(){delegate.onStart();}@Override public void onLayout(PrintAttributes old,PrintAttributes next,CancellationSignal signal,LayoutResultCallback cb,Bundle extras){delegate.onLayout(old,next,signal,cb,extras);}@Override public void onWrite(android.print.PageRange[] pages,ParcelFileDescriptor dest,CancellationSignal signal,WriteResultCallback cb){delegate.onWrite(pages,dest,signal,cb);}@Override public void onFinish(){delegate.onFinish();if(pending!=null&&pending.method.equals("print")){Pending x=pending;pending=null;success(x.id,x.reply,obj("completed",true));}}};((PrintManager)getSystemService(PRINT_SERVICE)).print(getString(R.string.app_name),adapter,new PrintAttributes.Builder().build());break;
            default:failure(id,reply,new IOException("지원하지 않는 Android 요청입니다"));
        }
    }
    void startSheetPrint(String id,JavaScriptReplyProxy reply,JSONObject params)throws Exception {
        if(!BuildConfig.STUDIO.equals("sheet"))throw new IOException("Sheet Studio 인쇄 요청만 지원합니다");
        if(pending!=null||chooser!=null||sheetPrintAdapter!=null)throw new IOException("다른 파일 작업이 진행 중입니다");
        Pending operation=new Pending(id,"sheetPrint",reply,null);pending=operation;
        io.execute(()->{
            Transfer file=null;
            try{
                Transfer candidate=transfer;if(candidate==null||!candidate.token.equals(params.getString("token"))||candidate.size!=candidate.written)throw new IOException("인쇄 파일을 완성하지 못했습니다");
                candidate.out.close();transfer=null;file=candidate;
                if(file.size<1||file.size>32L*1024*1024)throw new IOException("인쇄 문서는 32 MiB 이하여야 합니다");
                String html=new String(java.nio.file.Files.readAllBytes(file.file.toPath()),java.nio.charset.StandardCharsets.UTF_8);
                JSONObject paper=params.getJSONObject("paper");double width=paper.getDouble("width"),height=paper.getDouble("height");int pages=params.getInt("pageCount");
                String name=cleanName(params.optString("title","Sheet Studio"));if(name.length()>120)name=name.substring(0,120);final String title=name;
                String paperName=paper.optString("name","A4");
                runOnUiThread(()->{
                    if(destroyed||pending!=operation)return;
                    try{
                        sheetPrintAdapter=new SheetPrintAdapter(this,root,title,html,width,height,pages,()->finishSheetPrint(operation,null));
                        PrintAttributes attributes=SheetPrintAdapter.attributes(paperName,width,height);
                        sheetPrintJob=((PrintManager)getSystemService(PRINT_SERVICE)).print(title,sheetPrintAdapter,attributes);
                        if(sheetPrintJob==null)throw new IOException("Android 인쇄 서비스를 시작하지 못했습니다");
                    }catch(Exception error){finishSheetPrint(operation,error);}
                });
            }catch(Exception error){runOnUiThread(()->finishSheetPrint(operation,error));}
            finally{if(file!=null){file.file.delete();File folder=file.file.getParentFile();if(folder!=null)folder.delete();}}
        });
    }
    void finishSheetPrint(Pending operation,Exception error){
        if(pending!=operation)return;
        SheetPrintAdapter adapter=sheetPrintAdapter;PrintJob job=sheetPrintJob;sheetPrintAdapter=null;sheetPrintJob=null;pending=null;
        if(adapter!=null&&!adapter.finished)adapter.onFinish();
        if(destroyed)return;
        if(error==null&&adapter!=null&&adapter.error!=null)error=new IOException(adapter.error);
        if(error!=null)failure(operation.id,operation.reply,error);
        else {boolean cancelled=false;try{cancelled=job!=null&&job.isCancelled();}catch(Exception ignored){}success(operation.id,operation.reply,obj("dialogClosed",true,"cancelled",cancelled));}
        deliverIncoming();
    }
    void startOutput(String id,JavaScriptReplyProxy reply,Transfer t,String method){
        if(pending!=null){t.file.delete();failure(id,reply,new IOException("다른 파일 작업이 진행 중입니다"));return;}pending=new Pending(id,method,reply,t.file);pending.transferToken=t.token;
        try{if(method.equals("save"))startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(t.mime).putExtra(Intent.EXTRA_TITLE,t.file.getName()),SAVE);
        else{Uri uri=FileProvider.getUriForFile(this,getPackageName()+".files",t.file);Intent send=new Intent(Intent.ACTION_SEND).setType(t.mime).putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);send.setClipData(ClipData.newUri(getContentResolver(),t.file.getName(),uri));Intent chosen=new Intent(shareAction).setPackage(getPackageName()).putExtra("transferToken",t.token);int flags=PendingIntent.FLAG_UPDATE_CURRENT|(Build.VERSION.SDK_INT>=31?PendingIntent.FLAG_MUTABLE:0);PendingIntent receiver=PendingIntent.getBroadcast(this,t.token.hashCode(),chosen,flags);startActivityForResult(Intent.createChooser(send,"파일 공유",receiver.getIntentSender()),SHARE);}}
        catch(Exception e){pending=null;t.file.delete();failure(id,reply,e);}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);
        if(request==CHOOSE&&chooser!=null){ValueCallback<Uri[]> cb=chooser;chooser=null;cb.onReceiveValue(result==RESULT_OK&&data!=null&&data.getData()!=null?new Uri[]{data.getData()}:null);return;}
        Pending p=pending;if(p==null)return;
        if(request==OPEN&&p.method.equals("open")){pending=null;if(result!=RESULT_OK||data==null||data.getData()==null){success(p.id,p.reply,obj("cancelled",true));return;}work(p.id,p.reply,()->success(p.id,p.reply,importUri(data.getData())));}
        else if(request==SAVE&&p.method.equals("save")){pending=null;if(result!=RESULT_OK||data==null||data.getData()==null){p.file.delete();success(p.id,p.reply,obj("cancelled",true));return;}Uri uri=data.getData();work(p.id,p.reply,()->{try(InputStream input=new FileInputStream(p.file);OutputStream output=getContentResolver().openOutputStream(uri,"w")){if(output==null)throw new IOException("저장 위치를 열지 못했습니다");byte[] bytes=new byte[65536];int n;while((n=input.read(bytes))!=-1)output.write(bytes,0,n);output.flush();}finally{p.file.delete();}success(p.id,p.reply,obj("completed",true));});}
        else if(request==SHARE&&p.method.equals("share")){
            // Chooser completion and its selected-target broadcast are separate
            // asynchronous deliveries. Let the positive selection arrive before
            // treating an unselected chooser dismissal as cancellation.
            new Handler(Looper.getMainLooper()).postDelayed(()->{if(!destroyed&&pending==p){pending=null;success(p.id,p.reply,obj("cancelled",true));}},2000);
        }
    }
    JSONObject importUri(Uri uri) throws Exception {
        if (!"content".equals(uri.getScheme()))
            throw new IOException("Android 파일 선택기에서 파일을 선택해 주세요");
        if (imports.size() > 3) throw new IOException("읽기 대기 파일이 너무 많습니다");

        String name = "문서";
        String type = mime(getContentResolver().getType(uri));
        long reportedSize = -1;
        try (Cursor cursor = getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                if (!cursor.isNull(0)) name = cursor.getString(0);
                if (!cursor.isNull(1)) reportedSize = cursor.getLong(1);
            }
        }
        name = cleanName(name);
        boolean slidePptx = BuildConfig.STUDIO.equals("slide") && name.toLowerCase(Locale.ROOT).endsWith(".pptx");
        long limit = slidePptx ? 256L * 1024 * 1024 : LIMIT;
        String limitMessage = "Android 파일은 " + (limit / (1024 * 1024)) + " MiB 이하여야 합니다";
        if (reportedSize > limit) throw new IOException(limitMessage);

        File dir = new File(getCacheDir(), "imports");
        dir.mkdirs();
        File temp = File.createTempFile("open-", ".bin", dir);
        long length = 0;
        try (InputStream in = getContentResolver().openInputStream(uri);
             OutputStream out = new FileOutputStream(temp)) {
            if (in == null) throw new IOException("파일을 열지 못했습니다");
            byte[] bytes = new byte[65536];
            int n;
            while ((n = in.read(bytes)) != -1) {
                length += n;
                if (length > limit) throw new IOException(limitMessage);
                out.write(bytes, 0, n);
            }
        } catch (Exception e) {
            temp.delete();
            throw e;
        }
        String token = UUID.randomUUID().toString();
        ImportFile file = new ImportFile();
        file.file = temp;
        file.size = length;
        file.name = name;
        file.mime = type;
        imports.put(token, file);
        return obj("token", token, "name", name, "mime", type, "bytes", length,
            "requestId", UUID.randomUUID().toString());
    }
    static String cleanName(String value){String n=value.replaceAll("[\\\\/\\x00-\\x1f]","_").trim();if(n.isEmpty()||n.equals(".")||n.equals(".."))n="문서";if(n.length()>180)n=n.substring(n.length()-180);return n;}
    static String mime(String value){return value!=null&&value.matches("[a-zA-Z0-9.+_-]+/[a-zA-Z0-9.+_-]+")?value:"application/octet-stream";}
    static Uri intentUri(Intent i){if(i==null)return null;if(Intent.ACTION_SEND.equals(i.getAction()))return i.getParcelableExtra(Intent.EXTRA_STREAM);if(Intent.ACTION_VIEW.equals(i.getAction()))return i.getData();return null;}
    @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);Uri u=intentUri(i);if(u!=null){if(incoming!=null){Toast.makeText(this,"다른 파일을 읽고 있습니다. 잠시 뒤 다시 열어 주세요",Toast.LENGTH_LONG).show();return;}incoming=u;deliverIncoming();}}
    void deliverIncoming(){if(!ready||incoming==null)return;Uri uri=incoming;incoming=null;io.execute(()->{try{JSONObject f=importUri(uri);runOnUiThread(()->{if(!destroyed)web.evaluateJavascript("window.OfficeStudioHost&&window.OfficeStudioHost.receive("+f+")",null);});}catch(Exception e){runOnUiThread(()->Toast.makeText(this,"파일을 열지 못했습니다. 앱의 열기에서 다시 선택해 주세요",Toast.LENGTH_LONG).show());}});}
    JSONObject sheetInsets(Insets value) {
        float d=getResources().getDisplayMetrics().density;
        return obj("top",value.top/d,"right",value.right/d,"bottom",value.bottom/d,"left",value.left/d);
    }
    void publishSheetInsets(boolean force) {
        if (!BuildConfig.STUDIO.equals("sheet") || web==null) return;
        String script="window.dispatchEvent(new CustomEvent('sheet-studio-android-insets',{detail:"+
            obj("systemBars",sheetInsets(sheetBarInsets),"displayCutout",sheetInsets(sheetCutoutInsets),"displayCutoutRects",sheetCutoutRects)+"}));";
        if(force || !script.equals(sheetInsetScript)){sheetInsetScript=script;web.evaluateJavascript(script,null);}
    }
    void publishSheetPinch(MotionEvent event,String phase){
        double x=Float.isFinite(event.getX())?Math.max(0,Math.min(1,event.getX()/(double)Math.max(1,web.getWidth()))):.5;
        double y=Float.isFinite(event.getY())?Math.max(0,Math.min(1,event.getY()/(double)Math.max(1,web.getHeight()))):.5;
        JSONObject detail=obj("phase",phase,"scale",sheetTrackpadScale,"x",x,"y",y);
        web.evaluateJavascript("window.dispatchEvent(new CustomEvent('sheet-studio-android-pinch',{detail:"+detail+"}));",null);
    }
    boolean forwardSheetPinch(MotionEvent event){
        if(!BuildConfig.STUDIO.equals("sheet")||Build.VERSION.SDK_INT<34||web==null)return false;
        boolean pinch=event.getClassification()==MotionEvent.CLASSIFICATION_PINCH;
        int action=event.getActionMasked();
        if(!pinch&&!sheetTrackpadActive)return false;
        if(!pinch&&action!=MotionEvent.ACTION_UP&&action!=MotionEvent.ACTION_CANCEL){
            publishSheetPinch(event,"cancel");sheetTrackpadActive=false;return false;
        }
        if(!sheetTrackpadActive||action==MotionEvent.ACTION_DOWN){
            sheetTrackpadActive=true;sheetTrackpadScale=1;publishSheetPinch(event,"start");
        }
        if(action==MotionEvent.ACTION_CANCEL){publishSheetPinch(event,"cancel");sheetTrackpadActive=false;return true;}
        // API 34+ touchpad scales are relative to the previous sample, including
        // batched history. Consume only classified touchpad pinch; touchscreen
        // touches and ordinary trackpad scrolling keep the WebView route.
        if(pinch){
            boolean changed=false;
            for(int i=0;i<=event.getHistorySize();i++){
                float factor=i<event.getHistorySize()?event.getHistoricalAxisValue(MotionEvent.AXIS_GESTURE_PINCH_SCALE_FACTOR,i):event.getAxisValue(MotionEvent.AXIS_GESTURE_PINCH_SCALE_FACTOR);
                double next=sheetTrackpadScale*factor;
                if(Float.isFinite(factor)&&factor>0&&Double.isFinite(next)&&next>0){sheetTrackpadScale=next;changed|=factor!=1;}
            }
            if(changed)publishSheetPinch(event,"change");
        }
        if(action==MotionEvent.ACTION_UP){publishSheetPinch(event,"end");sheetTrackpadActive=false;}
        return true;
    }
    boolean forwardSheetWheel(MotionEvent event){
        if(!BuildConfig.STUDIO.equals("sheet")||event.getActionMasked()!=MotionEvent.ACTION_SCROLL||(KeyEvent.normalizeMetaState(event.getMetaState())&KeyEvent.META_CTRL_ON)==0||web==null)return false;
        float amount=event.getAxisValue(MotionEvent.AXIS_VSCROLL);
        if(!Float.isFinite(amount)||!Float.isFinite(event.getX())||!Float.isFinite(event.getY())||web.getWidth()==0||web.getHeight()==0)return true;
        if(amount==0)return false;
        // WebView can consume Ctrl+wheel before a cancellable DOM wheel event.
        // Forward this one native event to the shared sheet zoom controller;
        // ordinary scrolling and Word/Slide keep the default WebView route.
        double x=Math.max(0,Math.min(1,event.getX()/(double)web.getWidth())),y=Math.max(0,Math.min(1,event.getY()/(double)web.getHeight()));
        JSONObject detail=obj("ctrlKey",true,"deltaY",-((double)amount)*100,"x",x,"y",y,"buttons",event.getButtonState());
        web.evaluateJavascript("window.dispatchEvent(new CustomEvent('sheet-studio-android-wheel',{detail:"+detail+"}));",null);
        return true;
    }
    void applySheetSystemBars() {
        WindowInsetsControllerCompat bars=WindowCompat.getInsetsController(getWindow(),getWindow().getDecorView());
        bars.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        bars.setAppearanceLightStatusBars(false);bars.setAppearanceLightNavigationBars(false);
        bars.hide(hiddenSystemBarTypes);
        bars.show(WindowInsetsCompat.Type.systemBars() & ~hiddenSystemBarTypes);
        ViewCompat.requestApplyInsets(root);
    }
    void publishSlideInsets(boolean force) {
        if (!BuildConfig.STUDIO.equals("slide") || web == null || destroyed) return;
        float density = getResources().getDisplayMetrics().density;
        String[] edges = {"top", "right", "bottom", "left"};
        int[] pixels = {slideSafeInsets.top, slideSafeInsets.right, slideSafeInsets.bottom, slideSafeInsets.left};
        StringBuilder script = new StringBuilder("(()=>{const s=document.documentElement.style;");
        for (int i=0;i<edges.length;i++) script.append("s.setProperty('--studio-safe-area-inset-").append(edges[i]).append("','").append(pixels[i]/density).append("px');");
        script.append("})()");
        String next = script.toString();
        if (force || !next.equals(insetStyle)) { insetStyle = next; web.evaluateJavascript(next, null); }
    }
    void setSlideImmersive(boolean hidden) {
        if (!BuildConfig.STUDIO.equals("slide")) return;
        if (immersive != hidden) slideNavigationGeneration++;
        immersive = hidden;
        // Fill both the WebView and its parent so transitions/rotation cannot
        // expose the light editor window background around a presentation.
        int background = hidden ? android.graphics.Color.BLACK : 0xfff5f7fb;
        root.setBackgroundColor(background);
        web.setBackgroundColor(background);
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(background));
        WindowInsetsControllerCompat bars = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        bars.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        // Reclaim the status-bar row in home, viewer and editor as well. Leaving
        // a show restores navigation, while the status bar stays transient.
        bars.hide(WindowInsetsCompat.Type.statusBars());
        if (hidden) bars.hide(WindowInsetsCompat.Type.navigationBars() | WindowInsetsCompat.Type.ime());
        else bars.show(WindowInsetsCompat.Type.navigationBars());
        ViewCompat.requestApplyInsets(root);
    }
    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if(hasFocus&&BuildConfig.STUDIO.equals("word")&&web!=null&&!destroyed)web.requestFocus();
        if(!hasFocus)sheetTrackpadActive=false;
        if(hasFocus&&immersive&&BuildConfig.STUDIO.equals("word")&&root!=null){WindowInsetsControllerCompat bars=WindowCompat.getInsetsController(getWindow(),getWindow().getDecorView());bars.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);bars.hide(WindowInsetsCompat.Type.systemBars());ViewCompat.requestApplyInsets(root);}
        if (hasFocus && root != null && web != null && BuildConfig.STUDIO.equals("slide")) setSlideImmersive(immersive);
        if(hasFocus&&BuildConfig.STUDIO.equals("sheet")&&root!=null&&web!=null)applySheetSystemBars();
    }
    void publishWordCutout(Insets cutout){
        float density=getResources().getDisplayMetrics().density;
        String css="document.documentElement&&["+
            "['top',"+(cutout.top/density)+"],['right',"+(cutout.right/density)+"],"+
            "['bottom',"+(cutout.bottom/density)+"],['left',"+(cutout.left/density)+"]"+
            "].forEach(p=>document.documentElement.style.setProperty('--office-cutout-'+p[0],p[1]+'px'));";
        if(!css.equals(lastCutoutCss)){lastCutoutCss=css;web.evaluateJavascript(css,null);}
    }
    void hideFullscreen(){if(fullscreen==null)return;root.removeView(fullscreen);fullscreen=null;web.setVisibility(View.VISIBLE);if(fullscreenCallback!=null)fullscreenCallback.onCustomViewHidden();fullscreenCallback=null;if(BuildConfig.STUDIO.equals("slide"))web.requestFocus();}
    void requestSlideEscape() {
        slideNavigationGeneration++;
        if(web==null||destroyed)return;
        android.util.Log.d("SlideNavigation","Escape: document command, never close");
        web.evaluateJavascript("window.OfficeStudioHost?.escape?.()",null);
    }
    void requestSlideBack() {
        if(web==null||destroyed)return;
        final int generation=++slideNavigationGeneration;
        web.evaluateJavascript("window.OfficeStudioHost?.slideBack?.() ?? 'unavailable'",value->{
            if(destroyed||generation!=slideNavigationGeneration)return;
            android.util.Log.d("SlideNavigation","Back result="+value);
            if("\"close\"".equals(value)&&!immersive&&fullscreen==null)finish();
        });
    }
    void sheetEscape(KeyEvent event,String route){
        if((event==null||event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0)&&web!=null&&!destroyed){
            if(BuildConfig.DEBUG)android.util.Log.d("SheetInput","Escape via "+route);
            web.evaluateJavascript("window.dispatchEvent(new Event('sheet-studio-android-escape',{cancelable:true}))",null);
        }
    }
    boolean sheetKey(KeyEvent event,boolean beforeIme){
        if(event.getKeyCode()==KeyEvent.KEYCODE_ESCAPE){sheetEscape(event,beforeIme?"pre-ime":"activity");return true;}
        if(event.getKeyCode()!=KeyEvent.KEYCODE_BACK||beforeIme&&!sheetViewer&&!sheetBackKeyDown)return false;
        if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0){
            sheetBackKeyDown=true;
            if(sheetViewer)sheetEscape(event,"keyboard-back");
            else if(web!=null&&!destroyed)web.evaluateJavascript("window.dispatchEvent(new Event('sheet-studio-android-back',{cancelable:true}))",null);
        }
        // Consume key-up even when the first edge has already restored editing.
        if(event.getAction()==KeyEvent.ACTION_UP)sheetBackKeyDown=false;
        return true;
    }
    boolean handleSlideNavigationKey(KeyEvent event) {
        if(!BuildConfig.STUDIO.equals("slide"))return false;
        if(event.getKeyCode()==KeyEvent.KEYCODE_ESCAPE) {
            if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0)requestSlideEscape();
            return true;
        }
        // Android 13+ routes Back through OnBackInvokedCallback, including
        // keyboard Escape mapped to Back. Intercepting KEYCODE_BACK as well
        // can run two commands for one press (show -> viewer -> home).
        // Older Android still needs both edges consumed, even after exit.
        if(Build.VERSION.SDK_INT<33&&event.getKeyCode()==KeyEvent.KEYCODE_BACK&&(slideBackKeyDown||immersive||fullscreen!=null)) {
            if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0){slideBackKeyDown=true;requestSlideEscape();}
            if(event.getAction()==KeyEvent.ACTION_UP)slideBackKeyDown=false;
            return true;
        }
        return false;
    }
    boolean relayWordWheel(MotionEvent event){
        int meta=KeyEvent.normalizeMetaState(event.getMetaState());
        if(event.getActionMasked()!=MotionEvent.ACTION_SCROLL||(meta&(KeyEvent.META_CTRL_ON|KeyEvent.META_META_ON))==0)return false;
        float density=getResources().getDisplayMetrics().density;
        ViewConfiguration config=ViewConfiguration.get(this);
        float x=event.getX()/density,y=event.getY()/density;
        float dx=-event.getAxisValue(MotionEvent.AXIS_HSCROLL)*config.getScaledHorizontalScrollFactor()/density;
        float dy=-event.getAxisValue(MotionEvent.AXIS_VSCROLL)*config.getScaledVerticalScrollFactor()/density;
        if(!destroyed&&Float.isFinite(x)&&Float.isFinite(y)&&Float.isFinite(dx)&&Float.isFinite(dy)){
            // WebView can reserve modified mouse wheels for native page zoom.
            // Consume once and route to the document viewport, leaving normal
            // wheel scrolling and the other Studio apps on their usual path.
            web.evaluateJavascript("(()=>{const x="+x+",y="+y+";document.elementFromPoint(x,y)?.dispatchEvent(new WheelEvent('wheel',{bubbles:true,cancelable:true,clientX:x,clientY:y,deltaX:"+dx+",deltaY:"+dy+",deltaMode:0,ctrlKey:"+((meta&KeyEvent.META_CTRL_ON)!=0)+",metaKey:"+((meta&KeyEvent.META_META_ON)!=0)+"}))})()",null);
        }
        return true;
    }
    boolean handleWordEscape(KeyEvent event){
        if(!BuildConfig.STUDIO.equals("word")||event.getKeyCode()!=KeyEvent.KEYCODE_ESCAPE)return false;
        if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0&&web!=null&&!destroyed){
            web.evaluateJavascript("window.dispatchEvent(new Event('studio-native-escape',{cancelable:true}));",null);
            web.requestFocus();
        }
        return true;
    }
    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if(handleSlideNavigationKey(event))return true;
        if(BuildConfig.STUDIO.equals("sheet")&&sheetKey(event,false))return true;
        // WebView can consume Ctrl+P as a browser shortcut without delivering
        // a DOM key event. Word owns this shortcut and opens its document print
        // path once, including a hardware keyboard's held-key/release events.
        if(BuildConfig.STUDIO.equals("word")&&event.getKeyCode()==KeyEvent.KEYCODE_P&&
            (event.isCtrlPressed()||event.isMetaPressed()||wordPrintKeyDown)){
            if(event.getAction()==KeyEvent.ACTION_DOWN){
                if(event.getRepeatCount()==0&&web!=null&&!destroyed)
                    web.evaluateJavascript("window.dispatchEvent(new Event('studio-native-print'));",null);
                wordPrintKeyDown=true;
            }else if(event.getAction()==KeyEvent.ACTION_UP)wordPrintKeyDown=false;
            return true;
        }
        // Own the whole Escape press, not only key-up. Passing either half to
        // WebView/Android can turn the same press into a second back/close.
        if(handleWordEscape(event))return true;
        return super.dispatchKeyEvent(event);
    }
    void publishSheetInput() {
        if(!BuildConfig.STUDIO.equals("sheet")||web==null)return;
        android.content.res.Configuration config=getResources().getConfiguration();
        boolean keyboard=config.keyboard==android.content.res.Configuration.KEYBOARD_QWERTY && config.hardKeyboardHidden==android.content.res.Configuration.HARDKEYBOARDHIDDEN_NO;
        web.evaluateJavascript("window.dispatchEvent(new CustomEvent('sheet-studio-android-input',{detail:{hardwareKeyboard:"+keyboard+"}}));",null);
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration config) {
        super.onConfigurationChanged(config);publishSheetInput();if(root!=null)ViewCompat.requestApplyInsets(root);
    }
    @Override public void onBackPressed(){if(BuildConfig.STUDIO.equals("slide")){requestSlideBack();return;}if(BuildConfig.STUDIO.equals("sheet")&&sheetViewer){sheetEscape(null,"system-back");return;}if(BuildConfig.STUDIO.equals("sheet")&&root!=null){WindowInsetsCompat insets=ViewCompat.getRootWindowInsets(root);if(insets!=null&&insets.isVisible(WindowInsetsCompat.Type.ime())){WindowCompat.getInsetsController(getWindow(),getWindow().getDecorView()).hide(WindowInsetsCompat.Type.ime());return;}}if(fullscreen!=null){hideFullscreen();return;}if(web==null){finish();return;}if(BuildConfig.STUDIO.equals("sheet")){web.evaluateJavascript("window.dispatchEvent(new Event('sheet-studio-android-back',{cancelable:true}))",null);return;}web.evaluateJavascript("window.OfficeStudioHost?window.OfficeStudioHost.back():false",value->{if("false".equals(value)||"null".equals(value))finish();});}
    @Override protected void onPause(){if(web!=null)web.evaluateJavascript("document.dispatchEvent(new Event('visibilitychange'));window.dispatchEvent(new Event('pagehide'));",null);super.onPause();}
    @Override protected void onDestroy(){destroyed=true;if(slidePrint!=null)slidePrint.close();if(wordPrint!=null)wordPrint.close();if(sheetPrintJob!=null)try{sheetPrintJob.cancel();}catch(Exception ignored){}if(sheetPrintAdapter!=null)sheetPrintAdapter.onFinish();try{unregisterReceiver(shareReceiver);}catch(Exception ignored){}if(chooser!=null)chooser.onReceiveValue(null);io.execute(()->{if(transfer!=null)try{transfer.out.close();transfer.file.delete();}catch(Exception ignored){}for(ImportFile f:imports.values())f.file.delete();imports.clear();});io.shutdown();if(web!=null){root.removeView(web);web.destroy();}super.onDestroy();}
}
