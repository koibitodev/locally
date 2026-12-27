package dev.koibito.locally;
import android.content.Context;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.File;
import java.nio.file.Files;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class ProjectSmokeTest {
    @Test public void createSwitchImportAndDelete()throws Exception{
        Context ctx=ApplicationProvider.getApplicationContext();
        ProjectStore store=new ProjectStore(ctx);Project original=store.active();Project second=store.create("Local example");
        try{
            assertNotEquals(original.id,second.id);assertNotEquals(original.port,second.port);
            assertEquals(second.id,new ProjectStore(ctx).active().id);
            second.save("","dev","Frontend","index.html",second.port,true,"","#123456","Renamed",true,"content://dev.koibito.locally.smoke.tree/tree/root",false);
            assertEquals("Renamed",new ProjectStore(ctx).active().name);
            assertTrue(new ProjectStore(ctx).active().local);
            assertNotEquals(original.root,second.root);
            assertEquals("Local folder synced.",LocalImporter.sync(ctx,second,msg->{}));
            assertTrue(second.ready());
            assertTrue(new File(second.current(),"assets/main.css").isFile());
            assertEquals("body{color:red}",new String(Files.readAllBytes(new File(second.current(),"assets/main.css").toPath()),java.nio.charset.StandardCharsets.UTF_8));
            store.select(original.id);assertEquals(original.id,new ProjectStore(ctx).active().id);
        }finally{store.delete(second);store.select(original.id);}
        assertEquals(original.id,new ProjectStore(ctx).active().id);
    }
}
