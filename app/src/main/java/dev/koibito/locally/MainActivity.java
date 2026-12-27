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
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.core.view.GravityCompat;
import android.provider.DocumentsContract;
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
    private Project project; private ProjectStore projects; private DrawerLayout drawer;
    private String draftTree="",activePage=""; private TextView folderLabel; private boolean choosingFolder; private final ExecutorService io=Executors.newSingleThreadExecutor();
    private boolean fetching=false, settings=false; private String status=""; private WebView web; private LocalServer server;
    private LinearLayout content; private TextView statusView; private LinearProgressIndicator progress; private ValueCallback<Uri[]> chooser;
    private final ArrayDeque<String> console=new ArrayDeque<>(); private String origin;
    private final int PICK=40, PICK_FOLDER=41;
    @Override public void onCreate(Bundle state){super.onCreate(state); projects=new ProjectStore(this);project=projects.active();
        getOnBackPressedDispatcher().addCallback(this,new OnBackPressedCallback(true){@Override public void handleOnBackPressed(){ if(web!=null){if(web.canGoBack())web.goBack();else showPreviewActions();}else if(drawer!=null&&drawer.isDrawerOpen(GravityCompat.START))drawer.closeDrawer(GravityCompat.START);else if(settings)home();else if(fetching)Toast.makeText(MainActivity.this,"Fetch is still running",Toast.LENGTH_SHORT).show();else finish(); }});
        home();
    }
    private void showPreviewActions(){
        androidx.appcompat.app.AlertDialog dialog=new MaterialAlertDialogBuilder(this)
            .setTitle("Preview")
            .setNegativeButton("Stay",null)
            .setNeutralButton("Refresh",(d,w)->{WebView current=web;if(current!=null)current.post(()->{if(web==current){if(project.local){String page=activePage;stopWeb();syncOrFetch(page);}else current.reload();}});})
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
        scroll.addView(content,new ScrollView.LayoutParams(-1,-2));scroll.setOnApplyWindowInsetsListener((v,insets)->{android.graphics.Insets i=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());v.setPadding(i.left,i.top,i.right,i.bottom);return insets;});if(settings){drawer=null;setContentView(scroll);}else{
            drawer=new DrawerLayout(this);
            drawer.addView(scroll,new DrawerLayout.LayoutParams(-1,-1));
            ScrollView panel=new ScrollView(this);panel.setFillViewport(true);panel.setBackgroundColor(SURFACE);
            LinearLayout list=vertical();list.setPadding(dp(18),dp(20),dp(18),dp(20));panel.addView(list);
            list.addView(heading("Projects",24));gap(list,16);
            for(Project item:projects.all()){
                MaterialButton b=button(item.name+(item.id.equals(project.id)?"  ✓":""),item.id.equals(project.id),()->switchProject(item.id));
                b.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);b.setEnabled(!fetching);addButton(list,b);
                TextView mode=text(item.local?"Local":"Git",12,MUTED);mode.setPadding(dp(16),0,0,dp(8));list.addView(mode);
            }
            DrawerLayout.LayoutParams side=new DrawerLayout.LayoutParams(Math.min(dp(310),getResources().getDisplayMetrics().widthPixels-dp(48)),-1,GravityCompat.START);
            drawer.addView(panel,side);panel.setOnApplyWindowInsetsListener((v,insets)->{android.graphics.Insets i=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(i.left,i.top,0,i.bottom);return insets;});
            if(fetching)drawer.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED);
            setContentView(drawer);
        }
        scroll.post(()->{if(!scroll.isAttachedToWindow()||web!=null)return;
            WindowInsetsControllerCompat controller=WindowCompat.getInsetsController(w,scroll);
            controller.setAppearanceLightStatusBars(false);controller.setAppearanceLightNavigationBars(false);controller.show(WindowInsetsCompat.Type.systemBars());scroll.requestApplyInsets();
        });}
    private MaterialButton iconButton(int icon,String description,Runnable action){
        MaterialButton b=button("",false,action);b.setContentDescription(description);b.setIconResource(icon);
        b.setIconSize(dp(22));b.setIconPadding(0);b.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        b.setPadding(0,0,0,0);b.setMinWidth(0);b.setMinimumWidth(0);b.setStrokeWidth(0);b.setCornerRadius(dp(14));
        return b;
    }
    private void switchProject(String id){
        if(fetching||id.equals(project.id)){if(drawer!=null)drawer.closeDrawer(GravityCompat.START);return;}
        projects.select(id);project=projects.active();console.clear();status="";home();
        if(project.local&&!project.treeUri.isEmpty())syncOrFetch(null);
    }
    private void createProject(){
        if(fetching)return;
        TextInputLayout box=new TextInputLayout(this,null,com.google.android.material.R.attr.textInputOutlinedStyle);
        box.setHint("Project name");TextInputEditText name=new TextInputEditText(box.getContext());name.setSingleLine(true);box.addView(name);
        LinearLayout holder=vertical();holder.setPadding(dp(24),dp(8),dp(24),dp(4));holder.addView(box);
        androidx.appcompat.app.AlertDialog d=new MaterialAlertDialogBuilder(this).setTitle("New project").setView(holder).setNegativeButton("Cancel",null).setPositiveButton("Create",null).create();
        d.setOnShowListener(ignored->d.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{project=projects.create(value(name));status="";console.clear();d.dismiss();settings();}catch(Exception e){box.setError(message(e));}}));
        d.show();
    }
    private String folderName(String uri){
        if(uri.isEmpty())return "No folder selected";
        try{String id=DocumentsContract.getTreeDocumentId(Uri.parse(uri));int slash=id.lastIndexOf('/');return slash>=0?id.substring(slash+1):id;}catch(Exception e){return "Selected folder";}
    }
    private void home(){if(settings)projects.releaseUnusedTreeGrants();settings=false;shell();LinearLayout bar=new LinearLayout(this);bar.setGravity(Gravity.CENTER_VERTICAL);
        MaterialButton menu=iconButton(R.drawable.ic_menu,"Projects",()->{if(drawer!=null)drawer.openDrawer(GravityCompat.START);});menu.setEnabled(!fetching);
        bar.addView(menu,new LinearLayout.LayoutParams(dp(44),dp(48)));
        TextView brand=heading("Locally",26);brand.setSingleLine(true);bar.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
        MaterialButton plus=iconButton(R.drawable.ic_add,"New project",this::createProject),cfg=iconButton(R.drawable.ic_settings,"Settings",this::settings);
        plus.setEnabled(!fetching);cfg.setEnabled(!fetching);bar.addView(plus,new LinearLayout.LayoutParams(dp(46),dp(48)));bar.addView(cfg,new LinearLayout.LayoutParams(dp(46),dp(48)));content.addView(bar);gap(content,22);
        MaterialCardView card=new MaterialCardView(this);card.setCardBackgroundColor(SURFACE);card.setRadius(dp(22));card.setStrokeWidth(0);card.setCardElevation(0);LinearLayout inner=vertical();inner.setPadding(dp(20),dp(19),dp(20),dp(20));card.addView(inner);content.addView(card,new LinearLayout.LayoutParams(-1,-2));
        inner.addView(text(project.local?"LOCAL PROJECT":"GIT PROJECT",12,ACCENT));gap(inner,10);inner.addView(heading(project.name,23));gap(inner,6);
        inner.addView(text(project.local?folderName(project.treeUri):(project.repo.isEmpty()?"Repository not configured":project.repo+"  /  "+project.branch),14,MUTED));
        if(!project.local&&!project.repo.isEmpty())inner.addView(text(project.directory.isEmpty()?"Repository root":project.directory,13,MUTED));
        gap(inner,12);inner.addView(text(project.hasSnapshot()?"Available offline":project.local?"Choose or sync a folder":"Not downloaded",13,ACCENT));
        if(project.hasSnapshot()&&!project.local&&!project.sha().isEmpty()){String sha=project.sha();inner.addView(text("Commit "+sha.substring(0,Math.min(8,sha.length())),13,MUTED));}
        gap(content,20);progress=new LinearProgressIndicator(this);progress.setVisibility(View.GONE);progress.setIndeterminate(true);progress.setVisibility(fetching?View.VISIBLE:View.GONE);content.addView(progress);
        statusView=text(status.isEmpty()?(project.local?"Start syncs the latest local files.":project.ready()?"Ready to preview.":"Fetch a frontend to get started."):status,14,MUTED);content.addView(statusView);gap(content,14);
        MaterialButton fetch=button(fetching?"Working…":project.local?"Sync folder":"Fetch",false,()->syncOrFetch(null));fetch.setEnabled(!fetching&&(project.local?!project.treeUri.isEmpty():!project.repo.isEmpty()));addButton(content,fetch);gap(content,8);addStartButton();
        if(!project.local){gap(content,8);MaterialButton both=button("Fetch & start",false,()->syncOrFetch(project.entry));both.setEnabled(!fetching&&!project.repo.isEmpty());addButton(content,both);}
        gap(content,24);if(project.canRollback()){MaterialButton rollback=button("Switch to previous version",false,()->new MaterialAlertDialogBuilder(this).setTitle("Switch snapshot?").setMessage("The current version will become the previous version.").setNegativeButton("Cancel",null).setPositiveButton("Switch",(d,w)->{try{project.rollback();status="Snapshot switched.";}catch(Exception e){status=message(e);}home();}).show());rollback.setEnabled(!fetching);addButton(content,rollback);}
        if(!console.isEmpty())addButton(content,button("View browser console",false,this::showConsole));
    }
    private void addStartButton(){
        LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);
        MaterialButton start=button("Start",true,this::startWeb);
        start.setShapeAppearanceModel(start.getShapeAppearanceModel().toBuilder()
            .setTopRightCorner(CornerFamily.ROUNDED,dp(6)).setBottomRightCorner(CornerFamily.ROUNDED,dp(6)).build());
        start.setEnabled(!fetching&&(project.local?!project.treeUri.isEmpty():project.ready()));
        row.addView(start,new LinearLayout.LayoutParams(0,dp(58),1));
        MaterialButton more=button("",true,()->{});
        more.setShapeAppearanceModel(more.getShapeAppearanceModel().toBuilder()
            .setTopLeftCorner(CornerFamily.ROUNDED,dp(6)).setBottomLeftCorner(CornerFamily.ROUNDED,dp(6)).build());
        more.setContentDescription("Choose HTML page");more.setIconResource(R.drawable.ic_chevron_down);
        more.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);more.setIconPadding(0);more.setIconSize(dp(23));
        more.setPadding(0,0,0,0);more.setMinWidth(0);more.setMinimumWidth(0);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(dp(58),dp(58));params.leftMargin=dp(3);row.addView(more,params);
        more.setEnabled(!fetching&&!project.htmlPages().isEmpty());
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
    private void syncOrFetch(String launchPage){
        if(fetching)return;Project source=project;fetching=true;status=source.local?"Syncing folder…":"Checking GitHub…";home();
        io.execute(()->{try{
            Fetcher.Progress report=msg->runOnUiThread(()->{if(project.id.equals(source.id)){status=msg;if(statusView!=null)statusView.setText(msg);}});
            String result=source.local?LocalImporter.sync(this,source,report):Fetcher.fetch(source,report);
            runOnUiThread(()->{if(isFinishing()||isDestroyed())return;fetching=false;status=result;home();if(launchPage!=null)launchWeb(launchPage);});
        }catch(Exception e){runOnUiThread(()->{if(isFinishing()||isDestroyed())return;fetching=false;status=message(e);home();});}});
    }
    private static String message(Exception e){return e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();}
    private TextInputEditText field(String label,String value,int type){TextInputLayout wrap=new TextInputLayout(this,null,com.google.android.material.R.attr.textInputOutlinedStyle);wrap.setHint(label);TextInputEditText e=new TextInputEditText(wrap.getContext());e.setSingleLine(true);e.setInputType(type);e.setText(value);wrap.addView(e,new LinearLayout.LayoutParams(-1,-2));content.addView(wrap);gap(content,12);return e;}
    private String value(TextInputEditText e){return e.getText()==null?"":e.getText().toString().trim();}
    private void chooseFolder(){
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION|Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        if(!draftTree.isEmpty())intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI,Uri.parse(draftTree));
        choosingFolder=true;try{startActivityForResult(intent,PICK_FOLDER);}catch(Exception e){choosingFolder=false;Toast.makeText(this,message(e),Toast.LENGTH_LONG).show();}
    }
    private void settings(){
        if(fetching)return;settings=true;shell();draftTree=project.treeUri;
        content.addView(heading("Project settings",28));gap(content,18);
        TextInputEditText name=field("Project name",project.name,InputType.TYPE_CLASS_TEXT);
        RadioGroup modes=new RadioGroup(this);modes.setOrientation(RadioGroup.HORIZONTAL);
        RadioButton git=new RadioButton(this);git.setId(View.generateViewId());git.setText("Git");
        RadioButton local=new RadioButton(this);local.setId(View.generateViewId());local.setText("Local");
        modes.addView(git,new RadioGroup.LayoutParams(0,dp(48),1));modes.addView(local,new RadioGroup.LayoutParams(0,dp(48),1));content.addView(modes);gap(content,12);
        LinearLayout parent=content,gitFields=vertical(),localFields=vertical();
        parent.addView(gitFields);parent.addView(localFields);
        content=gitFields;content.addView(heading("GitHub source",18));gap(content,12);
        TextInputEditText repo=field("Repository (owner/name)",project.repo,InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS),branch=field("Branch",project.branch,InputType.TYPE_CLASS_TEXT),dir=field("Frontend directory (blank = root)",project.directory,InputType.TYPE_CLASS_TEXT);
        String token="";try{token=project.token();}catch(Exception ignored){}
        TextInputEditText pat=field("GitHub PAT (optional for public repos)",token,InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        content=localFields;content.addView(heading("Local folder",18));gap(content,8);
        folderLabel=text(folderName(draftTree),14,MUTED);content.addView(folderLabel);gap(content,8);addButton(content,button("Choose folder",false,this::chooseFolder));gap(content,14);
        content=parent;
        modes.setOnCheckedChangeListener((group,id)->{boolean isLocal=id==local.getId();gitFields.setVisibility(isLocal?View.GONE:View.VISIBLE);localFields.setVisibility(isLocal?View.VISIBLE:View.GONE);if(isLocal&&draftTree.isEmpty()&&!choosingFolder&&group.hasWindowFocus())chooseFolder();});
        modes.check(project.local?local.getId():git.getId());gap(content,12);
        content.addView(heading("Preview",18));gap(content,12);
        TextInputEditText entry=field("Entry file",project.entry,InputType.TYPE_CLASS_TEXT),port=field("Server port",String.valueOf(project.port),InputType.TYPE_CLASS_NUMBER),statusColor=field("Webpage status bar (hex)",project.statusColor,InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        SwitchMaterial spa=new SwitchMaterial(this);spa.setText("SPA navigation fallback");spa.setChecked(project.spa);content.addView(spa);
        SwitchMaterial hide=new SwitchMaterial(this);hide.setText("Hide preview status bar");hide.setChecked(project.hideStatus);content.addView(hide);gap(content,14);
        addButton(content,button("Save settings",true,()->{try{
            int n=Integer.parseInt(value(port));if(!projects.portAvailable(project.id,n))throw new IllegalArgumentException("Another project uses this port.");
            boolean isLocal=modes.getCheckedRadioButtonId()==local.getId();
            project.save(value(repo),value(branch),value(dir).replaceAll("/+$",""),value(entry),n,spa.isChecked(),value(pat),value(statusColor),value(name),isLocal,draftTree,hide.isChecked());
            status="Settings saved.";home();if(isLocal)syncOrFetch(null);
        }catch(Exception ex){new MaterialAlertDialogBuilder(this).setTitle("Check your settings").setMessage(message(ex)).setPositiveButton("OK",null).show();}}));gap(content,8);addButton(content,button("Cancel",false,this::home));gap(content,18);
        addButton(content,button("Clear project website storage",false,()->new MaterialAlertDialogBuilder(this).setTitle("Clear website storage?").setMessage("Clears this project's local website storage. Source files are kept. Cookies are shared by the loopback host.").setNegativeButton("Cancel",null).setPositiveButton("Clear",(d,w)->{clearProjectStorage();Toast.makeText(this,"Website storage cleared",Toast.LENGTH_SHORT).show();}).show()));
        gap(content,18);MaterialButton delete=button("Delete project",false,()->new MaterialAlertDialogBuilder(this).setTitle("Delete "+project.name+"?").setMessage("Only Locally's saved settings and private snapshot are removed. The original folder or repository is not modified.").setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{try{clearProjectStorage();project=projects.delete(project);status="Project deleted.";console.clear();home();if(project.local)syncOrFetch(null);}catch(Exception e){Toast.makeText(this,message(e),Toast.LENGTH_LONG).show();}}).show());
        delete.setTextColor(0xffffb4ab);delete.setEnabled(projects.size()>1);addButton(content,delete);if(projects.size()==1)content.addView(text("Create another project before deleting this one.",12,MUTED));
    }
    private void clearProjectStorage(){
        WebStorage.getInstance().deleteOrigin("http://127.0.0.1:"+project.port);
        CookieManager.getInstance().setCookie("http://127.0.0.1:"+project.port,"locally_session=; Max-Age=0; Path=/");
    }
    private void startWeb(){startWeb(project.entry);}
    private void startWeb(String page){if(fetching||web!=null)return;if(project.local){syncOrFetch(page);return;}launchWeb(page);}
    private void launchWeb(String requested){if(fetching||web!=null||!project.hasSnapshot())return;
        String chosen=requested;if(!new java.io.File(project.current(),chosen).isFile()){
            if(project.local&&!project.htmlPages().isEmpty())chosen=project.htmlPages().get(0);
            else{status="Entry file not found: "+chosen;home();return;}
        }
        final String page=chosen;activePage=page;
        try{
        origin="http://127.0.0.1:"+project.port;String key=project.key()+"\n"+project.port;
        if(!key.equals(project.prefs.getString("browserSource",""))){clearProjectStorage();project.prefs.edit().putString("browserSource",key).apply();}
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
            return WindowInsets.CONSUMED;
        });
        setContentView(frame);
        WebView preview=web;frame.post(()->{if(web!=preview||!frame.isAttachedToWindow())return;
            WindowInsetsControllerCompat c=WindowCompat.getInsetsController(w,frame);
            c.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            c.setAppearanceLightStatusBars(ColorUtils.calculateLuminance(barColor)>0.179);
            c.setAppearanceLightNavigationBars(ColorUtils.calculateLuminance(barColor)>0.179);
            if(project.hideStatus)c.hide(WindowInsetsCompat.Type.statusBars());else c.show(WindowInsetsCompat.Type.statusBars());
            c.show(WindowInsetsCompat.Type.navigationBars());frame.requestApplyInsets();
        });web.loadUrl(origin+"/"+Uri.encode(page,"/"));
    }catch(Exception e){fetching=false;stopWeb();status="Couldn't start: "+message(e);home();}}
    private void log(String s){if(console.size()>=150)console.removeFirst();console.addLast(s.length()>1000?s.substring(0,1000):s);}
    private void showConsole(){ScrollView scroll=new ScrollView(this);TextView t=text(String.join("\n\n",console),12,TEXT);t.setTypeface(Typeface.MONOSPACE);t.setTextIsSelectable(true);t.setPadding(dp(20),dp(12),dp(20),dp(12));scroll.addView(t);new MaterialAlertDialogBuilder(this).setTitle("Browser console").setView(scroll).setNeutralButton("Clear",(d,w)->{console.clear();home();}).setPositiveButton("Close",null).show();}
    private void download(String url,String agent,String disposition,String mime){Uri u=Uri.parse(url);if(!"https".equals(u.getScheme())&&!("http".equals(u.getScheme())&&"127.0.0.1".equals(u.getHost())&&u.getPort()==project.port)){Toast.makeText(this,"This download URL is not supported.",Toast.LENGTH_LONG).show();return;}String name=URLUtil.guessFileName(url,disposition,mime);new MaterialAlertDialogBuilder(this).setTitle("Download file?").setMessage(name).setNegativeButton("Cancel",null).setPositiveButton("Download",(d,w)->{try{DownloadManager.Request r=new DownloadManager.Request(u);r.setTitle(name);r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);r.setDestinationInExternalPublicDir(android.os.Environment.DIRECTORY_DOWNLOADS,name);r.addRequestHeader("User-Agent",agent);String cookie=CookieManager.getInstance().getCookie(url);if(cookie!=null)r.addRequestHeader("Cookie",cookie);((DownloadManager)getSystemService(DOWNLOAD_SERVICE)).enqueue(r);Toast.makeText(this,"Download queued",Toast.LENGTH_SHORT).show();}catch(Exception e){Toast.makeText(this,message(e),Toast.LENGTH_LONG).show();}}).show();}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==PICK_FOLDER){choosingFolder=false;if(result==RESULT_OK&&data!=null&&data.getData()!=null&&settings){try{
            Uri uri=data.getData();getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);
            draftTree=uri.toString();if(folderLabel!=null)folderLabel.setText(folderName(draftTree));
        }catch(Exception e){Toast.makeText(this,"Cannot retain folder permission: "+message(e),Toast.LENGTH_LONG).show();}}return;}if(request==PICK&&chooser!=null){chooser.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result,data));chooser=null;}}
    private void stopWeb(){if(chooser!=null){chooser.onReceiveValue(null);chooser=null;}if(web!=null){WebView old=web;web=null;setContentView(new android.widget.FrameLayout(this));old.stopLoading();old.destroy();}if(server!=null){server.stop();server=null;}home();}
    @Override public void onWindowFocusChanged(boolean hasFocus){
        super.onWindowFocusChanged(hasFocus);
        if(hasFocus&&web!=null&&web.isAttachedToWindow()){
            WindowInsetsControllerCompat controller=WindowCompat.getInsetsController(getWindow(),web);
            controller.setAppearanceLightStatusBars(ColorUtils.calculateLuminance(Color.parseColor(project.statusColor))>0.179);
            if(project.hideStatus)controller.hide(WindowInsetsCompat.Type.statusBars());else controller.show(WindowInsetsCompat.Type.statusBars());
        }
    }
    @Override protected void onDestroy(){if(web!=null){web.destroy();web=null;}if(server!=null){server.stop();server=null;}io.shutdown();super.onDestroy();}
}
