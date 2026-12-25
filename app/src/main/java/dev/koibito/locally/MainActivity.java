package dev.koibito.locally;

import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.core.view.WindowCompat;
import androidx.core.graphics.ColorUtils;
import com.google.android.material.shape.CornerFamily;
import androidx.appcompat.widget.PopupMenu;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.switchmaterial.SwitchMaterial;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import java.util.*;
import java.util.concurrent.*;

public class MainActivity extends AppCompatActivity {
    private static final int BG=0xff101311, SURFACE=0xff1b211d, TEXT=0xffedf3ef, MUTED=0xffa9b8ae, ACCENT=0xffb7e7cc;
    private Project project; private final ExecutorService io=Executors.newSingleThreadExecutor();
    private boolean fetching=false, settings=false; private String status=""; private WebView web; private LocalServer server;
    private LinearLayout content; private TextView statusView; private LinearProgressIndicator progress; private ValueCallback<Uri[]> chooser;
    private final ArrayDeque<String> console=new ArrayDeque<>(); private String origin;
    private final int PICK=40;
    @Override public void onCreate(Bundle state){super.onCreate(state); project=new Project(this);
        getOnBackPressedDispatcher().addCallback(this,new OnBackPressedCallback(true){@Override public void handleOnBackPressed(){ if(web!=null){if(web.canGoBack())web.goBack();else showPreviewActions();}else if(settings)home();else if(fetching)Toast.makeText(MainActivity.this,"Fetch is still running",Toast.LENGTH_SHORT).show();else finish(); }});
        home();
    }
    private void showPreviewActions(){
        androidx.appcompat.app.AlertDialog dialog=new MaterialAlertDialogBuilder(this)
            .setTitle("Preview")
            .setNegativeButton("Stay",null)
            .setNeutralButton("Refresh",(d,w)->{WebView current=web;if(current!=null)current.post(()->{if(web==current)current.reload();});})
            .setPositiveButton("Leave",(d,w)->stopWeb()).create();
        dialog.show();
    }
    private int dp(float v){return (int)(v*getResources().getDisplayMetrics().density+.5f);}
    private LinearLayout vertical(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
    private void gap(LinearLayout p,int h){View v=new View(this);p.addView(v,new LinearLayout.LayoutParams(1,dp(h)));}
    private TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);return t;}
    private TextView heading(String s,int size){TextView t=text(s,size,TEXT);t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return t;}
    private MaterialButton button(String name,boolean filled,Runnable action){MaterialButton b=new MaterialButton(this,null,filled?com.google.android.material.R.attr.materialButtonStyle:com.google.android.material.R.attr.materialButtonOutlinedStyle);b.setText(name);b.setAllCaps(false);b.setTextSize(15);b.setCornerRadius(dp(18));b.setMinimumHeight(dp(56));b.setOnClickListener(v->action.run());return b;}
    private void addButton(LinearLayout row,MaterialButton b){row.addView(b,new LinearLayout.LayoutParams(-1,dp(58)));}
    private void shell(){Window w=getWindow();w.setStatusBarColor(Color.TRANSPARENT);w.setNavigationBarColor(Color.TRANSPARENT);w.setStatusBarContrastEnforced(false);w.setNavigationBarContrastEnforced(false);WindowCompat.setDecorFitsSystemWindows(w,false);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(BG);content=vertical();content.setPadding(dp(22),dp(20),dp(22),dp(26));
        scroll.addView(content,new ScrollView.LayoutParams(-1,-2));scroll.setOnApplyWindowInsetsListener((v,insets)->{android.graphics.Insets i=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());v.setPadding(i.left,i.top,i.right,i.bottom);return insets;});setContentView(scroll);
        scroll.post(()->{if(!scroll.isAttachedToWindow()||web!=null)return;
            WindowInsetsControllerCompat controller=WindowCompat.getInsetsController(w,scroll);
            controller.setAppearanceLightStatusBars(false);controller.setAppearanceLightNavigationBars(false);controller.show(WindowInsetsCompat.Type.systemBars());scroll.requestApplyInsets();
        });}
    private void home(){settings=false;shell(); LinearLayout bar=new LinearLayout(this);bar.setGravity(Gravity.CENTER_VERTICAL);
        TextView brand=heading("Locally",30);bar.addView(brand,new LinearLayout.LayoutParams(0,-2,1));MaterialButton cfg=button("Settings",false,()->settings());cfg.setEnabled(!fetching);bar.addView(cfg,new LinearLayout.LayoutParams(-2,dp(48)));content.addView(bar);gap(content,24);
        MaterialCardView card=new MaterialCardView(this);card.setCardBackgroundColor(SURFACE);card.setRadius(dp(22));card.setStrokeWidth(0);card.setCardElevation(0);LinearLayout inner=vertical();inner.setPadding(dp(20),dp(19),dp(20),dp(20));card.addView(inner);content.addView(card,new LinearLayout.LayoutParams(-1,-2));
        TextView state=text(project.ready()?"READY TO LAUNCH":"NOT DOWNLOADED",12,ACCENT);state.setLetterSpacing(.09f);inner.addView(state);gap(inner,12);inner.addView(heading(project.repo,22));gap(inner,6);inner.addView(text(project.branch+"  /  "+(project.directory.isEmpty()?"repository root":project.directory),14,MUTED));
        if(project.ready()){gap(inner,14);String sha=project.sha();inner.addView(text("Commit "+sha.substring(0,Math.min(8,sha.length())),13,TEXT));inner.addView(text("Fetched "+android.text.format.DateFormat.format("dd MMM · HH:mm",project.prefs.getLong("date",0)),13,MUTED));}
        gap(content,20);progress=new LinearProgressIndicator(this);progress.setVisibility(View.GONE);progress.setIndeterminate(true);progress.setVisibility(fetching?View.VISIBLE:View.GONE);content.addView(progress);statusView=text(status.isEmpty()?(project.ready()?"Available offline.":"Fetch a frontend to get started."):status,14,MUTED);content.addView(statusView);gap(content,14);
        MaterialButton fetch=button(fetching?"Fetching…":"Fetch",false,()->fetch(false));fetch.setEnabled(!fetching);addButton(content,fetch);gap(content,8);addStartButton();
        gap(content,8);MaterialButton both=button("Fetch & start",false,()->fetch(true));both.setEnabled(!fetching);addButton(content,both);
        gap(content,24);if(project.canRollback()){MaterialButton rollback=button("Switch to previous version",false,()->new MaterialAlertDialogBuilder(this).setTitle("Switch snapshot?").setMessage("The current version will become the previous version.").setNegativeButton("Cancel",null).setPositiveButton("Switch",(d,w)->{try{project.rollback();status="Snapshot switched.";}catch(Exception e){status=message(e);}home();}).show());rollback.setEnabled(!fetching);addButton(content,rollback);}
        if(!console.isEmpty())addButton(content,button("View browser console",false,()->showConsole()));
    }
    private void addStartButton(){
        LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);
        MaterialButton start=button("Start",true,this::startWeb);
        start.setShapeAppearanceModel(start.getShapeAppearanceModel().toBuilder()
            .setTopRightCorner(CornerFamily.ROUNDED,dp(6)).setBottomRightCorner(CornerFamily.ROUNDED,dp(6)).build());
        start.setEnabled(project.ready()&&!fetching);
        row.addView(start,new LinearLayout.LayoutParams(0,dp(58),1));
        MaterialButton more=button("",true,()->{});
        more.setShapeAppearanceModel(more.getShapeAppearanceModel().toBuilder()
            .setTopLeftCorner(CornerFamily.ROUNDED,dp(6)).setBottomLeftCorner(CornerFamily.ROUNDED,dp(6)).build());
        more.setContentDescription("Choose HTML page");more.setIconResource(R.drawable.ic_chevron_down);
        more.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);more.setIconPadding(0);more.setIconSize(dp(23));
        more.setPadding(0,0,0,0);more.setMinWidth(0);more.setMinimumWidth(0);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(dp(58),dp(58));params.leftMargin=dp(3);row.addView(more,params);
        more.setEnabled(project.ready()&&!fetching&&!project.htmlPages().isEmpty());
        more.setOnClickListener(v->showPages(more));
        content.addView(row,new LinearLayout.LayoutParams(-1,-2));
    }
    private void showPages(View anchor){
        List<String> pages=project.htmlPages();if(pages.isEmpty())return;
        PopupMenu popup=new PopupMenu(this,anchor,Gravity.END);
        for(int i=0;i<pages.size();i++){
            String file=pages.get(i);popup.getMenu().add(0,i,i,file.substring(0,file.length()-5));
        }
        popup.setOnMenuItemClickListener(item->{int index=item.getItemId();if(index>=0&&index<pages.size())startWeb(pages.get(index));return true;});
        popup.show();
    }
    private void fetch(boolean launch){if(fetching)return; fetching=true;status="Checking GitHub…";home();io.execute(()->{try{String result=Fetcher.fetch(project,msg->runOnUiThread(()->{status=msg;if(statusView!=null)statusView.setText(msg);}));runOnUiThread(()->{if(isFinishing()||isDestroyed())return;fetching=false;status=result;home();if(launch)startWeb();});}catch(Exception e){runOnUiThread(()->{if(isFinishing()||isDestroyed())return;fetching=false;status=message(e);home();});}});}
    private static String message(Exception e){return e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();}
    private TextInputEditText field(String label,String value,int type){TextInputLayout wrap=new TextInputLayout(this,null,com.google.android.material.R.attr.textInputOutlinedStyle);wrap.setHint(label);TextInputEditText e=new TextInputEditText(wrap.getContext());e.setSingleLine(true);e.setInputType(type);e.setText(value);wrap.addView(e,new LinearLayout.LayoutParams(-1,-2));content.addView(wrap);gap(content,12);return e;}
    private String value(TextInputEditText e){return e.getText()==null?"":e.getText().toString().trim();}
    private void settings(){if(fetching)return;settings=true;shell();content.addView(heading("Settings",30));gap(content,20);content.addView(heading("GitHub source",18));gap(content,12);
        TextInputEditText repo=field("Repository (owner/name)",project.repo,InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS), branch=field("Branch",project.branch,InputType.TYPE_CLASS_TEXT), dir=field("Frontend directory (blank = root)",project.directory,InputType.TYPE_CLASS_TEXT), entry=field("Entry file",project.entry,InputType.TYPE_CLASS_TEXT);
        String token="";try{token=project.token();}catch(Exception e){status="Stored token cannot be decrypted. Enter it again.";}
        TextInputEditText pat=field("GitHub PAT (optional for public repos)",token,InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);content.addView(text("Use a fine-grained token with Contents: read-only access. It stays on this device.",13,MUTED));gap(content,20);
        content.addView(heading("Local preview",18));gap(content,12);TextInputEditText port=field("Server port",String.valueOf(project.port),InputType.TYPE_CLASS_NUMBER);
        TextInputEditText statusColor=field("Webpage status bar (hex)",project.statusColor,InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        SwitchMaterial spa=new SwitchMaterial(this);spa.setText("SPA navigation fallback");spa.setChecked(project.spa);content.addView(spa);gap(content,14);
        addButton(content,button("Save settings",true,()->{try{String folder=value(dir).replaceAll("/+$","");project.save(value(repo),value(branch),folder,value(entry),Integer.parseInt(value(port)),spa.isChecked(),value(pat),value(statusColor));status="Settings saved.";home();}catch(Exception ex){new MaterialAlertDialogBuilder(this).setTitle("Check your settings").setMessage(message(ex)).setPositiveButton("OK",null).show();}}));gap(content,8);addButton(content,button("Cancel",false,this::home));gap(content,18);
        addButton(content,button("Clear browser data",false,()->new MaterialAlertDialogBuilder(this).setTitle("Clear browser data?").setMessage("Cookies and website storage will be removed. Downloaded frontend files are kept.").setNegativeButton("Cancel",null).setPositiveButton("Clear",(d,w)->{clearBrowserData();Toast.makeText(this,"Browser data cleared",Toast.LENGTH_SHORT).show();}).show()));}
    private void clearBrowserData(){clearBrowserData(null);}
    private void clearBrowserData(Runnable after){WebStorage.getInstance().deleteAllData();WebView temp=new WebView(this);temp.clearCache(true);temp.clearHistory();temp.destroy();CookieManager.getInstance().removeAllCookies(ignored->{CookieManager.getInstance().flush();if(after!=null&&!isFinishing()&&!isDestroyed())after.run();});}
    private void startWeb(){startWeb(project.entry);}
    private void startWeb(String page){if(!project.ready()||fetching||web!=null)return;
        if(!page.equals(project.entry)&&!project.htmlPages().contains(page))return;
        try{
        origin="http://127.0.0.1:"+project.port;String key=project.key()+"\n"+project.port;
        if(!key.equals(project.prefs.getString("browserSource",""))){fetching=true;status="Preparing browser…";home();clearBrowserData(()->{project.prefs.edit().putString("browserSource",key).apply();fetching=false;startWeb(page);});return;}
        String token=UUID.randomUUID().toString();server=new LocalServer(project,token,page);server.start(5000,false);
        CookieManager cm=CookieManager.getInstance();cm.setAcceptCookie(true);cm.setCookie(origin,"locally_session="+token+"; Path=/; HttpOnly; SameSite=Strict");cm.flush();
        web=new WebView(this);web.setBackgroundColor(BG);WebSettings ws=web.getSettings();ws.setJavaScriptEnabled(true);ws.setDomStorageEnabled(true);ws.setAllowFileAccess(false);ws.setAllowContentAccess(false);ws.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);ws.setCacheMode(WebSettings.LOAD_NO_CACHE);ws.setMediaPlaybackRequiresUserGesture(true);ws.setSupportMultipleWindows(false);CookieManager.getInstance().setAcceptThirdPartyCookies(web,false);
        web.setWebViewClient(new WebViewClient(){@Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest req){Uri u=req.getUrl();if("http".equals(u.getScheme())&&"127.0.0.1".equals(u.getHost())&&u.getPort()==project.port)return false;if(!req.isForMainFrame())return false; if("https".equals(u.getScheme())||"http".equals(u.getScheme())){try{startActivity(new Intent(Intent.ACTION_VIEW,u));}catch(Exception ignored){} }return true;}
            @Override public void onReceivedError(WebView v,WebResourceRequest r,WebResourceError e){if(r.isForMainFrame())log("Page error: "+e.getDescription());}
            @Override public boolean onRenderProcessGone(WebView v,RenderProcessGoneDetail detail){stopWeb();status="WebView stopped. Try starting again.";home();return true;}});
        web.setWebChromeClient(new WebChromeClient(){@Override public boolean onConsoleMessage(ConsoleMessage m){log(m.messageLevel()+": "+m.message()+" (line "+m.lineNumber()+")");return true;}@Override public boolean onShowFileChooser(WebView w,ValueCallback<Uri[]> callback,FileChooserParams p){if(chooser!=null)chooser.onReceiveValue(null);chooser=callback;try{startActivityForResult(p.createIntent(),PICK);return true;}catch(Exception e){chooser.onReceiveValue(null);chooser=null;return true;}}});
        web.setDownloadListener((url,userAgent,disposition,mime,length)->download(url,userAgent,disposition,mime));
        final int barColor=Color.parseColor(project.statusColor);
        final FrameLayout frame=new FrameLayout(this);frame.setBackgroundColor(barColor);
        frame.addView(web,new FrameLayout.LayoutParams(-1,-1));
        Window w=getWindow();WindowCompat.setDecorFitsSystemWindows(w,false);
        w.setStatusBarColor(Color.TRANSPARENT);w.setNavigationBarColor(Color.TRANSPARENT);
        w.setStatusBarContrastEnforced(false);w.setNavigationBarContrastEnforced(false);
        frame.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.statusBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.navigationBars());
            android.graphics.Insets ime=insets.getInsets(WindowInsets.Type.ime());
            v.setPadding(bars.left,bars.top,bars.right,Math.max(bars.bottom,ime.bottom));
            if(v.isAttachedToWindow()){
                WindowInsetsControllerCompat controller=WindowCompat.getInsetsController(w,v);
                controller.setAppearanceLightStatusBars(ColorUtils.calculateLuminance(barColor)>0.179);
                controller.setAppearanceLightNavigationBars(ColorUtils.calculateLuminance(barColor)>0.179);
            }
            return insets;
        });
        setContentView(frame);
        WebView preview=web;frame.post(()->{if(web!=preview||!frame.isAttachedToWindow())return;
            WindowInsetsControllerCompat c=WindowCompat.getInsetsController(w,frame);
            c.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            c.setAppearanceLightStatusBars(ColorUtils.calculateLuminance(barColor)>0.179);
            c.setAppearanceLightNavigationBars(ColorUtils.calculateLuminance(barColor)>0.179);
            c.show(WindowInsetsCompat.Type.statusBars());
            c.hide(WindowInsetsCompat.Type.navigationBars());frame.requestApplyInsets();
        });web.loadUrl(origin+"/"+Uri.encode(page,"/"));
    }catch(Exception e){fetching=false;stopWeb();status="Couldn't start: "+message(e);home();}}
    private void log(String s){if(console.size()>=150)console.removeFirst();console.addLast(s.length()>1000?s.substring(0,1000):s);}
    private void showConsole(){ScrollView scroll=new ScrollView(this);TextView t=text(String.join("\n\n",console),12,TEXT);t.setTypeface(Typeface.MONOSPACE);t.setTextIsSelectable(true);t.setPadding(dp(20),dp(12),dp(20),dp(12));scroll.addView(t);new MaterialAlertDialogBuilder(this).setTitle("Browser console").setView(scroll).setNeutralButton("Clear",(d,w)->{console.clear();home();}).setPositiveButton("Close",null).show();}
    private void download(String url,String agent,String disposition,String mime){Uri u=Uri.parse(url);if(!"https".equals(u.getScheme())&&!("http".equals(u.getScheme())&&"127.0.0.1".equals(u.getHost())&&u.getPort()==project.port)){Toast.makeText(this,"This download URL is not supported.",Toast.LENGTH_LONG).show();return;}String name=URLUtil.guessFileName(url,disposition,mime);new MaterialAlertDialogBuilder(this).setTitle("Download file?").setMessage(name).setNegativeButton("Cancel",null).setPositiveButton("Download",(d,w)->{try{DownloadManager.Request r=new DownloadManager.Request(u);r.setTitle(name);r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);r.setDestinationInExternalPublicDir(android.os.Environment.DIRECTORY_DOWNLOADS,name);r.addRequestHeader("User-Agent",agent);String cookie=CookieManager.getInstance().getCookie(url);if(cookie!=null)r.addRequestHeader("Cookie",cookie);((DownloadManager)getSystemService(DOWNLOAD_SERVICE)).enqueue(r);Toast.makeText(this,"Download queued",Toast.LENGTH_SHORT).show();}catch(Exception e){Toast.makeText(this,message(e),Toast.LENGTH_LONG).show();}}).show();}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==PICK&&chooser!=null){chooser.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result,data));chooser=null;}}
    private void stopWeb(){if(chooser!=null){chooser.onReceiveValue(null);chooser=null;}if(web!=null){WebView old=web;web=null;setContentView(new android.widget.FrameLayout(this));old.stopLoading();old.destroy();}if(server!=null){server.stop();server=null;}home();}
    @Override public void onWindowFocusChanged(boolean hasFocus){
        super.onWindowFocusChanged(hasFocus);
        if(hasFocus&&web!=null&&web.isAttachedToWindow()){
            WindowInsetsControllerCompat controller=WindowCompat.getInsetsController(getWindow(),web);
            controller.setAppearanceLightStatusBars(ColorUtils.calculateLuminance(Color.parseColor(project.statusColor))>0.179);
            controller.show(WindowInsetsCompat.Type.statusBars());
        }
    }
    @Override protected void onDestroy(){if(web!=null){web.destroy();web=null;}if(server!=null){server.stop();server=null;}io.shutdown();super.onDestroy();}
}
