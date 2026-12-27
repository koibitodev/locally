package dev.koibito.locally;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import java.io.*;
import java.util.*;

/** Read-only SAF tree import. Publish a complete snapshot only after validation. */
final class LocalImporter {
    private final ContentResolver resolver;
    private final Uri tree;
    private final Fetcher.Progress progress;
    private final Set<String> visited=new HashSet<>();
    private long total;
    private int count;
    private LocalImporter(Context context,Uri tree,Fetcher.Progress progress){resolver=context.getContentResolver();this.tree=tree;this.progress=progress;}
    static String sync(Context context,Project p,Fetcher.Progress progress)throws Exception{
        if(p.treeUri.isEmpty())throw new IOException("Choose a folder in Project settings.");
        Uri tree=Uri.parse(p.treeUri);
        if(!"content".equals(tree.getScheme())||!DocumentsContract.isTreeUri(tree))throw new IOException("Invalid folder. Choose it again.");
        String name=UUID.randomUUID().toString();File staging=new File(p.root,name);
        if(!staging.mkdir())throw new IOException("Cannot create local snapshot.");
        boolean installed=false;
        try{
            progress.update("Reading local folder…");
            LocalImporter importer=new LocalImporter(context,tree,progress);
            importer.copy(DocumentsContract.getTreeDocumentId(tree),staging,0);
            if(!new File(staging,p.entry).isFile()&&Project.htmlPages(staging).isEmpty())throw new IOException("No entry HTML or top-level HTML files found.");
            if(!p.prefs.edit().putString("current",name).putString("source",p.key()).putString("sha","").putLong("date",System.currentTimeMillis()).remove("previous").remove("previousSource").remove("previousSha").commit())throw new IOException("Cannot activate local snapshot.");
            installed=true;File[] dirs=p.root.listFiles();if(dirs!=null)for(File d:dirs)if(!d.getName().equals(name))Fetcher.delete(d);
            return "Local folder synced.";
        }catch(SecurityException e){throw new IOException("Folder access was revoked. Choose it again in Settings.");}
        finally{if(!installed)Fetcher.delete(staging);}
    }
    private void copy(String id,File dest,int depth)throws IOException{
        if(depth>64||!visited.add(id))throw new IOException("Folder nesting is too deep or cyclic.");
        Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,id);
        String[] columns={Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE};
        try(Cursor c=resolver.query(children,columns,null,null,null)){
            if(c==null)throw new IOException("Cannot read folder.");
            while(c.moveToNext()){
                if(++count>Fetcher.MAX_FILES)throw new IOException("Folder contains too many files.");
                String child=c.getString(0),name=c.getString(1),mime=c.getString(2);
                if(name==null||!Project.safePath(name)||name.contains("/")||child==null)throw new IOException("Unsafe file name in folder.");
                File out=new File(dest,name);
                if(out.exists())throw new IOException("Duplicate file name in folder.");
                if(Document.MIME_TYPE_DIR.equals(mime)){if(!out.mkdir())throw new IOException("Cannot create folder.");copy(child,out,depth+1);}
                else{
                    Uri doc=DocumentsContract.buildDocumentUriUsingTree(tree,child);
                    try(InputStream in=resolver.openInputStream(doc);OutputStream os=new BufferedOutputStream(new FileOutputStream(out))){
                        if(in==null)throw new IOException("Cannot read "+name);
                        byte[] buf=new byte[32768];for(int n;(n=in.read(buf))!=-1;){total+=n;if(total>Fetcher.MAX)throw new IOException("Local folder exceeds 192 MB.");os.write(buf,0,n);}
                    }
                }
                if(count%30==0)progress.update("Reading "+count+" items…");
            }
        }
    }
}
