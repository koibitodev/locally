package dev.koibito.locally;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.UriPermission;
import android.provider.DocumentsContract;
import android.content.Intent;
import java.util.*;
import org.json.JSONArray;

final class ProjectStore {
    private final Context context;
    final SharedPreferences index;
    private final List<String> ids=new ArrayList<>();
    ProjectStore(Context c){
        context=c.getApplicationContext();index=context.getSharedPreferences("project_index",Context.MODE_PRIVATE);
        try{JSONArray a=new JSONArray(index.getString("ids","[\"default\"]"));for(int i=0;i<a.length();i++){
            String id=a.getString(i);if(id.matches("default|[a-f0-9-]{36}")&&!ids.contains(id))ids.add(id);
        }}catch(Exception ignored){}
        if(ids.isEmpty())ids.add("default");
    }
    List<Project> all(){List<Project> result=new ArrayList<>();for(String id:ids)result.add(new Project(context,id));return result;}
    Project active(){String id=index.getString("active",ids.get(0));return new Project(context,ids.contains(id)?id:ids.get(0));}
    int size(){return ids.size();}
    void select(String id){if(!ids.contains(id))throw new IllegalArgumentException("Project not found.");index.edit().putString("active",id).apply();}
    static String validateName(String raw){String s=raw.trim();if(s.isEmpty()||s.length()>60||s.indexOf('\n')>=0)throw new IllegalArgumentException("Enter a project name (1–60 characters).");return s;}
    boolean portAvailable(String id,int port){for(Project p:all())if(!p.id.equals(id)&&p.port==port)return false;return true;}
    Project create(String raw){
        String name=validateName(raw);String id=UUID.randomUUID().toString();
        int port=Math.max(8766,index.getInt("nextPort",8766));while(!portAvailable(id,port)&&port<65535)port++;
        if(port>65535||!portAvailable(id,port))throw new IllegalStateException("No free project ports.");
        Project p=new Project(context,id);if(!p.prefs.edit().putString("name",name).putInt("port",port).putString("repo","").commit())throw new IllegalStateException("Cannot save project.");
        ids.add(id);if(!index.edit().putString("ids",new JSONArray(ids).toString()).putString("active",id).putInt("nextPort",port+1).commit()){ids.remove(id);throw new IllegalStateException("Cannot save projects.");}
        return new Project(context,id);
    }
    void releaseUnusedTreeGrants(){
        Set<String> used=new HashSet<>();for(Project p:all())if(!p.treeUri.isEmpty())used.add(p.treeUri);
        for(UriPermission grant:context.getContentResolver().getPersistedUriPermissions()){
            if(DocumentsContract.isTreeUri(grant.getUri())&&!used.contains(grant.getUri().toString())){
                int flags=(grant.isReadPermission()?Intent.FLAG_GRANT_READ_URI_PERMISSION:0)|(grant.isWritePermission()?Intent.FLAG_GRANT_WRITE_URI_PERMISSION:0);
                try{context.getContentResolver().releasePersistableUriPermission(grant.getUri(),flags);}catch(SecurityException ignored){}
            }
        }
    }
    Project delete(Project p){
        if(ids.size()<=1)throw new IllegalStateException("Create another project before deleting the last one.");
        if(!ids.contains(p.id))throw new IllegalStateException("Project not found.");
        List<String> next=new ArrayList<>(ids);next.remove(p.id);String active=next.get(0);
        if(!index.edit().putString("ids",new JSONArray(next).toString()).putString("active",active).commit())throw new IllegalStateException("Cannot delete project.");
        ids.clear();ids.addAll(next);p.prefs.edit().clear().commit();Fetcher.delete(p.root);return new Project(context,active);
    }
}
