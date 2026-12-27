package dev.koibito.locally;

import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class LauncherSmokeTest {
    private static View byText(View view, String text) {
        if (view instanceof TextView && text.contentEquals(((TextView)view).getText())) return view;
        if(view.getContentDescription()!=null&&text.contentEquals(view.getContentDescription()))return view;
        if (view instanceof ViewGroup) {
            ViewGroup parent=(ViewGroup)view;
            for(int i=0;i<parent.getChildCount();i++) {
                View found=byText(parent.getChildAt(i),text);
                if(found!=null)return found;
            }
        }
        return null;
    }

    @Test public void coldLaunchAndSettings() {
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity->{
                View root=activity.getWindow().getDecorView();
                assertNotNull(byText(root,"Locally"));
                assertNotNull(byText(root,"Fetch"));
                View settings=byText(root,"Settings");
                assertNotNull(settings);
                assertTrue(settings.performClick());
                assertNotNull(byText(root,"GitHub source"));
                View cancel=byText(root,"Cancel");
                assertNotNull(cancel);
                assertTrue(cancel.performClick());
                assertNotNull(byText(root,"Locally"));
            });
            scenario.recreate();
            scenario.onActivity(activity->assertNotNull(byText(activity.getWindow().getDecorView(),"Start")));
        }
    }
}
