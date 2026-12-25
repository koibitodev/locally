package dev.koibito.locally;

import fi.iki.elonen.NanoHTTPD;
import java.io.*;
import java.util.*;

final class LocalServer extends NanoHTTPD {
    private final File root; private final String entry, token; private final boolean spa; private final int port;
    LocalServer(Project p,String token,String page) { super("127.0.0.1",p.port); root=p.current(); entry=page; spa=p.spa; this.token=token; port=p.port; }
    @Override public Response serve(IHTTPSession s) {
        String host=s.getHeaders().getOrDefault("host","");
        if(!host.equals("127.0.0.1:"+port)) return error(Response.Status.FORBIDDEN,"Invalid host");
        String cookies=s.getHeaders().getOrDefault("cookie",""); boolean authorized=false;
        for(String c:cookies.split(";")) if(c.trim().equals("locally_session="+token)) authorized=true;
        if(!authorized) return error(Response.Status.FORBIDDEN,"Open from Locally");
        if(s.getMethod()!=Method.GET&&s.getMethod()!=Method.HEAD) return error(Response.Status.METHOD_NOT_ALLOWED,"Read only");
        try {
            String path=s.getUri(); if(path.contains("\\")||path.indexOf(0)>=0) return error(Response.Status.FORBIDDEN,"Invalid path");
            for(String part:path.split("/")) if(part.equals("..")||part.equals(".")) return error(Response.Status.FORBIDDEN,"Invalid path");
            File f=new File(root,path.startsWith("/")?path.substring(1):path);
            if(!f.getCanonicalPath().equals(root.getCanonicalPath())&&!f.getCanonicalPath().startsWith(root.getCanonicalPath()+File.separator)) return error(Response.Status.FORBIDDEN,"Invalid path");
            if(f.isDirectory()) f=new File(f,path.equals("/")?entry:"index.html");
            String accept=s.getHeaders().getOrDefault("accept","");
            if(!f.isFile()&&spa&&accept.contains("text/html")&&!path.substring(path.lastIndexOf('/')+1).contains(".")) f=new File(root,entry);
            if(!f.isFile()) return error(Response.Status.NOT_FOUND,"Not found");
            String mime=mime(f.getName()); long size=f.length(), first=0,last=size-1; String range=s.getHeaders().get("range");
            Response.Status status=Response.Status.OK;
            if(range!=null&&range.matches("bytes=[0-9]*-[0-9]*")&&size>0) {
                String[] pair=range.substring(6).split("-",-1);
                if(pair[0].isEmpty()) { if(pair[1].isEmpty()) return error(Response.Status.RANGE_NOT_SATISFIABLE,"Invalid range"); first=Math.max(0,size-Long.parseLong(pair[1])); }
                else { first=Long.parseLong(pair[0]); if(!pair[1].isEmpty()) last=Math.min(last,Long.parseLong(pair[1])); }
                if(first>last||first>=size) {Response r=error(Response.Status.RANGE_NOT_SATISFIABLE,"Invalid range");r.addHeader("Content-Range","bytes */"+size);return r;}
                status=Response.Status.PARTIAL_CONTENT;
            }
            FileInputStream in=new FileInputStream(f); try {in.getChannel().position(first);}catch(IOException e){in.close();throw e;}
            Response r=newFixedLengthResponse(status,mime,in,last-first+1); r.addHeader("Accept-Ranges","bytes");
            if(status==Response.Status.PARTIAL_CONTENT) r.addHeader("Content-Range","bytes "+first+"-"+last+"/"+size);
            headers(r); return r;
        } catch(Exception e) { return error(Response.Status.INTERNAL_ERROR,"Cannot read resource"); }
    }
    static String mime(String name) {
        String ext=name.substring(name.lastIndexOf('.')+1).toLowerCase(Locale.ROOT);
        switch(ext) {case "html":case "htm":return "text/html; charset=utf-8";case "js":case "mjs":return "text/javascript; charset=utf-8";case "css":return "text/css; charset=utf-8";case "json":case "map":return "application/json";case "svg":return "image/svg+xml";case "wasm":return "application/wasm";case "woff":return "font/woff";case "woff2":return "font/woff2";case "webp":return "image/webp";case "avif":return "image/avif";case "webmanifest":return "application/manifest+json";default:String m=java.net.URLConnection.guessContentTypeFromName(name);return m==null?"application/octet-stream":m;}
    }
    private static Response error(Response.Status status,String text){Response r=newFixedLengthResponse(status,"text/plain; charset=utf-8",text);headers(r);return r;}
    private static void headers(Response r){r.addHeader("Cache-Control","no-store");r.addHeader("X-Content-Type-Options","nosniff");}
}
