package dev.koibito.locally;

import android.net.Uri;
import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.zip.*;

final class Fetcher {
    interface Progress { void update(String message); }
    static final long MAX=192L*1024*1024;
    static final int MAX_FILES=20000;
    static String fetch(Project p, Progress progress) throws Exception {
        Project.validate(p.repo,p.branch,p.directory,p.entry,p.port);
        String token=p.token(), base="https://api.github.com/repos/"+p.repo;
        progress.update("Checking branch…");
        String sha;
        HttpURLConnection conn=open(base+"/commits/"+Uri.encode(p.branch), token, false);
        try(InputStream in=conn.getInputStream()) { sha=new JSONObject(new String(readLimited(in, 2*1024*1024),StandardCharsets.UTF_8)).getString("sha"); }
        finally { conn.disconnect(); }
        if(!sha.matches("[a-fA-F0-9]{40}")) throw new IOException("Invalid commit received.");
        if(p.ready() && sha.equals(p.sha())) return "Already up to date.";
        String name=UUID.randomUUID().toString(), old=p.prefs.getString("current","none"), previous=p.prefs.getString("previous","none");
        File staging=new File(p.root,name); if(!staging.mkdir()) throw new IOException("Cannot create download directory.");
        boolean installed=false;
        try {
            progress.update("Downloading and extracting…");
            conn=open(base+"/zipball/"+sha,token,true);
            try(InputStream raw=conn.getInputStream(); InputStream limited=new Limited(raw,MAX); ZipInputStream zip=new ZipInputStream(new BufferedInputStream(limited))) {
                extract(zip,staging,p.directory,progress);
            } finally { conn.disconnect(); }
            if(!new File(staging,p.entry).isFile()) throw new IOException("Entry file not found: "+p.entry+". Check the directory or download a compiled frontend.");
            if(!p.prefs.edit().putString("previous",old).putString("previousSource",p.prefs.getString("source",""))
               .putString("previousSha",p.sha()).putLong("previousDate",p.prefs.getLong("date",0))
               .putString("current",name).putString("source",p.key()).putString("sha",sha).putLong("date",System.currentTimeMillis()).commit()) throw new IOException("Could not activate download.");
            installed=true;
            File[] dirs=p.root.listFiles(); if(dirs!=null) for(File d:dirs) if(!d.getName().equals(name)&&!d.getName().equals(old)) delete(d);
            return "Frontend updated.";
        } finally { if(!installed) delete(staging); }
    }
    static HttpURLConnection open(String address,String token,boolean archive) throws IOException {
        URL url=new URL(address);
        for(int redirects=0;redirects<5;redirects++) {
            String host=url.getHost();
            if(!url.getProtocol().equals("https") || !(host.equals("api.github.com") || archive&&host.equals("codeload.github.com"))) throw new IOException("Unexpected GitHub redirect.");
            HttpURLConnection c=(HttpURLConnection)url.openConnection(); c.setConnectTimeout(20000); c.setReadTimeout(30000); c.setInstanceFollowRedirects(false);
            c.setRequestProperty("User-Agent","Locally-Android/1.0");
            if(host.equals("api.github.com")) { c.setRequestProperty("Accept","application/vnd.github+json"); c.setRequestProperty("X-GitHub-Api-Version","2022-11-28"); if(!token.isEmpty()) c.setRequestProperty("Authorization","Bearer "+token); }
            int code=c.getResponseCode();
            if(code>=300&&code<400) { String next=c.getHeaderField("Location"); c.disconnect(); if(next==null) throw new IOException("Missing redirect."); url=new URL(url,next); continue; }
            if(code==200) return c;
            c.disconnect();
            throw new IOException(code==401?"GitHub token is invalid or expired.":code==403||code==429?"GitHub access denied or rate limit reached.":code==404?"Repository or branch not found. Check access and settings.":"GitHub returned HTTP "+code);
        }
        throw new IOException("Too many GitHub redirects.");
    }
    static void extract(ZipInputStream zip,File dest,String directory,Progress progress) throws IOException {
        long total=0; int entries=0,files=0; byte[] buffer=new byte[32768]; String prefix=directory.isEmpty()?"":directory+"/";
        for(ZipEntry e;(e=zip.getNextEntry())!=null;) {
            if(++entries>MAX_FILES) throw new IOException("Archive contains too many entries.");
            String n=e.getName(); int slash=n.indexOf('/'); String rel=slash<0?"":n.substring(slash+1);
            boolean selected=rel.startsWith(prefix)&&rel.length()>prefix.length()&&!e.isDirectory();
            OutputStream out=null;
            try {
                if(selected) {
                    String path=rel.substring(prefix.length()); if(!Project.safePath(path)) throw new IOException("Unsafe archive path.");
                    File f=new File(dest,path); if(!f.getCanonicalPath().startsWith(dest.getCanonicalPath()+File.separator)) throw new IOException("Unsafe archive path.");
                    File parent=f.getParentFile(); if(!parent.isDirectory()&&!parent.mkdirs()) throw new IOException("Cannot create directory.");
                    if(f.exists()) throw new IOException("Duplicate archive path.");
                    out=new BufferedOutputStream(new FileOutputStream(f)); files++;
                }
                for(int len;(len=zip.read(buffer))!=-1;) { total+=len; if(total>MAX) throw new IOException("Repository archive exceeds 192 MB unpacked."); if(out!=null) out.write(buffer,0,len); }
            } finally { if(out!=null) out.close(); }
            zip.closeEntry(); if(selected&&files%30==0) progress.update("Extracted "+files+" files…");
        }
        if(files==0) throw new IOException("Frontend directory not found or empty.");
    }
    static byte[] readLimited(InputStream in,int max) throws IOException { ByteArrayOutputStream out=new ByteArrayOutputStream(); byte[] b=new byte[8192]; for(int n;(n=in.read(b))!=-1;) { if(out.size()+n>max) throw new IOException("Response too large."); out.write(b,0,n); } return out.toByteArray(); }
    static void delete(File f) { File[] list=f.listFiles(); if(list!=null) for(File x:list) delete(x); f.delete(); }
    static final class Limited extends FilterInputStream {
        long remaining; Limited(InputStream in,long max){super(in);remaining=max;}
        void count(int n)throws IOException {if(n>0&&(remaining-=n)<0)throw new IOException("Archive exceeds download limit.");}
        @Override public int read()throws IOException {int n=super.read();if(n!=-1)count(1);return n;}
        @Override public int read(byte[] b,int off,int len)throws IOException {int n=super.read(b,off,len);count(n);return n;}
    }
}
