package dev.koibito.locally;
import org.junit.Test;
import org.junit.Rule;
import org.junit.rules.TemporaryFolder;
import java.io.*;
import java.nio.file.Files;
import java.util.zip.*;
import static org.junit.Assert.*;
public class FetcherTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();
    private ZipInputStream zip(String... paths) throws IOException {
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(ZipOutputStream out=new ZipOutputStream(bytes)){for(String path:paths){out.putNextEntry(new ZipEntry(path));out.write("hello".getBytes());out.closeEntry();}}
        return new ZipInputStream(new ByteArrayInputStream(bytes.toByteArray()));
    }
    @Test public void extractsOnlyFrontend() throws Exception {
        File root=temp.newFolder();try(ZipInputStream z=zip("repo/Backend/private.txt","repo/Frontend/index.html","repo/Frontend/js/app.js")){Fetcher.extract(z,root,"Frontend",s->{});}
        assertTrue(new File(root,"index.html").isFile());assertTrue(new File(root,"js/app.js").isFile());assertFalse(new File(root,"Backend/private.txt").exists());
    }
    @Test(expected=IOException.class) public void rejectsZipSlip() throws Exception {try(ZipInputStream z=zip("repo/Frontend/../escape")){Fetcher.extract(z,temp.newFolder(),"Frontend",s->{});}}
    @Test(expected=IOException.class) public void rejectsMissingFolder() throws Exception {try(ZipInputStream z=zip("repo/Backend/x")){Fetcher.extract(z,temp.newFolder(),"Frontend",s->{});}}
    @Test public void validatesPaths(){assertTrue(Project.safePath("assets/main.js"));assertFalse(Project.safePath("a/../b"));assertFalse(Project.safePath("/a"));assertFalse(Project.safePath("a//b"));}
    @Test public void rootHtmlMenuIsSortedLimitedAndNeverRecursive() throws Exception {
        File root=temp.newFolder();
        for(int i=12;i>=0;i--) new File(root,String.format(java.util.Locale.ROOT,"page%02d.html",i)).createNewFile();
        new File(root,"notes.txt").createNewFile();
        File nested=new File(root,"nested.html");nested.mkdir();
        new File(nested,"aaa.html").createNewFile();
        java.util.List<String> pages=Project.htmlPages(root);
        assertEquals(10,pages.size());assertEquals("page00.html",pages.get(0));assertEquals("page09.html",pages.get(9));
        assertFalse(pages.contains("nested.html"));assertFalse(pages.contains("aaa.html"));
    }
    @Test public void normalizesStatusBarColor(){assertEquals("#A1B2C3",Project.normalizeColor("a1b2c3"));}
    @Test(expected=IllegalArgumentException.class) public void rejectsBadColor(){Project.normalizeColor("#123");}
    @Test public void servesModuleMime(){assertEquals("text/javascript; charset=utf-8",LocalServer.mime("app.mjs"));assertEquals("application/wasm",LocalServer.mime("module.wasm"));}
}
