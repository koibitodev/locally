package dev.koibito.locally;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.inspector.WindowInspector;
import android.widget.Button;
import android.webkit.WebView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.File;
import java.io.FileWriter;
import java.util.concurrent.atomic.AtomicReference;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.matcher.ViewMatchers.withContentDescription;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class PreviewSmokeTest {
    private static void write(File root,String name,String title)throws Exception{
        try(FileWriter out=new FileWriter(new File(root,name))){out.write("<!doctype html><title>"+title+"</title><input id='input' type='text'><p>"+title+"</p>");}
    }
    private static WebView findWeb(View view){
        if(view instanceof WebView)return (WebView)view;
        if(view instanceof ViewGroup){ViewGroup g=(ViewGroup)view;for(int i=0;i<g.getChildCount();i++){WebView found=findWeb(g.getChildAt(i));if(found!=null)return found;}}
        return null;
    }
    private static void awaitTitle(ActivityScenario<MainActivity> scenario,String title)throws Exception{
        long deadline=System.currentTimeMillis()+20000;
        AtomicReference<String> actual=new AtomicReference<>();
        while(System.currentTimeMillis()<deadline){
            scenario.onActivity(a->{WebView web=findWeb(a.getWindow().getDecorView());actual.set(web==null?null:web.getTitle());});
            if(title.equals(actual.get()))return;
            Thread.sleep(250);
        }
        fail("Expected page "+title+", got "+actual.get());
    }
    private static Button findButton(View view,String label){
        if(view instanceof Button && label.contentEquals(((Button)view).getText()) && view.isShown())return (Button)view;
        if(view instanceof ViewGroup){ViewGroup g=(ViewGroup)view;for(int i=0;i<g.getChildCount();i++){Button found=findButton(g.getChildAt(i),label);if(found!=null)return found;}}
        return null;
    }
    // The system's transient navigation bars can leave emulator windows without focus
    // while Espresso is picking a root. Invoke the actual back callback and dialog
    // button without Espresso's window-focus requirement.
    private static void clickPreviewDialog(ActivityScenario<MainActivity> scenario,String label){
        scenario.onActivity(a->a.getOnBackPressedDispatcher().onBackPressed());
        scenario.onActivity(a->{
            for(View root:WindowInspector.getGlobalWindowViews()){
                Button action=findButton(root,label);
                if(action!=null){assertTrue(action.performClick());return;}
            }
            fail("Visible dialog action not found: "+label);
        });
    }
    @Test public void chooseRootHtmlRefreshAndReturn() throws Exception {
        Context ctx=ApplicationProvider.getApplicationContext();
        Project project=new Project(ctx);
        File snapshot=new File(project.root,"smoke-preview");snapshot.mkdirs();
        write(snapshot,"index.html","Main page");write(snapshot,"details.html","Details page");
        File nested=new File(snapshot,"nested");nested.mkdirs();write(nested,"ignored.html","Nested page");
        project.prefs.edit().clear().putString("current",snapshot.getName()).putString("source",project.key())
            .putString("sha","0123456789").putString("statusColor","#18334A").putString("browserSource",project.key()+"\n"+project.port).commit();
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
            onView(withContentDescription("Choose HTML page")).perform(click());
            onView(withText("details")).perform(click());
            awaitTitle(scenario,"Details page");
            scenario.onActivity(a->{
                WebView web=findWeb(a.getWindow().getDecorView());assertNotNull(web);
                View parent=(View)web.getParent();
                assertEquals(Color.parseColor("#18334A"),((ColorDrawable)parent.getBackground()).getColor());
                assertTrue(parent.getRootWindowInsets().isVisible(WindowInsets.Type.statusBars()));
            });
            write(snapshot,"details.html","Refreshed page");
            clickPreviewDialog(scenario,"Refresh");
            awaitTitle(scenario,"Refreshed page");
            clickPreviewDialog(scenario,"Leave");
            scenario.onActivity(a->{Button start=findButton(a.getWindow().getDecorView(),"Start");assertNotNull(start);assertTrue(start.performClick());});
            awaitTitle(scenario,"Main page");
            clickPreviewDialog(scenario,"Leave");
        }finally{project.prefs.edit().clear().commit();Fetcher.delete(snapshot);}
    }
}
