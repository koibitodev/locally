package dev.koibito.locally;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import java.io.File;
import java.util.*;

final class Project {
    final SharedPreferences prefs;
    final File root;
    final String id;
    String name, treeUri;
    boolean local, hideStatus;
    String repo, branch, directory, entry;
    int port;
    static final String DEFAULT_STATUS_COLOR="#101311";
    String statusColor;
    boolean spa;
    Project(Context c) { this(c,"default"); }
    Project(Context c,String id) {
        this.id=id;
        prefs = c.getSharedPreferences(id.equals("default")?"locally":"project_"+id, Context.MODE_PRIVATE);
        root = id.equals("default")?new File(c.getFilesDir(),"snapshots"):new File(new File(c.getFilesDir(),"projects"),id);
        root.mkdirs();
        name=prefs.getString("name","Default project"); local=prefs.getBoolean("local",false);
        treeUri=prefs.getString("treeUri","");hideStatus=prefs.getBoolean("hideStatus",false);
        repo = prefs.getString("repo", "koibitodev/chat"); branch = prefs.getString("branch", "dev");
        directory = prefs.getString("directory", "Frontend"); entry = prefs.getString("entry", "index.html");
        port = prefs.getInt("port", 8765); spa = prefs.getBoolean("spa", true);
        String saved=prefs.getString("statusColor",DEFAULT_STATUS_COLOR);
        try {statusColor=normalizeColor(saved);} catch(IllegalArgumentException e){statusColor=DEFAULT_STATUS_COLOR;}
    }
    static String normalizeColor(String value) {
        String s=value.trim();
        if(!s.startsWith("#"))s="#"+s;
        if(!s.matches("#[0-9a-fA-F]{6}"))throw new IllegalArgumentException("Status bar color must be a 6-digit hex color (e.g. #101311).");
        return s.toUpperCase(Locale.ROOT);
    }
    static List<String> htmlPages(File root) {
        File[] files=root.listFiles(f->f.isFile() && f.getName().toLowerCase(Locale.ROOT).endsWith(".html") && f.getName().length()>5 && safePath(f.getName()));
        List<String> names=new ArrayList<>();
        if(files!=null) {
            for(File file:files)names.add(file.getName());
            names.sort(String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder()));
        }
        return new ArrayList<>(names.subList(0,Math.min(10,names.size())));
    }
    List<String> htmlPages(){return hasSnapshot()?htmlPages(current()):Collections.emptyList();}
    boolean hasSnapshot(){return key().equals(prefs.getString("source",""))&&current().isDirectory();}
    String key() { if(local)return "local\n"+treeUri+"\n"+entry; return repo + "\n" + branch + "\n" + directory + "\n" + entry; }
    boolean ready() { return (!local||!treeUri.isEmpty()) && key().equals(prefs.getString("source", "")) && new File(current(), entry).isFile(); }
    File current() { return new File(root, prefs.getString("current", "none")); }
    boolean canRollback() { return !local && ready() && key().equals(prefs.getString("previousSource", "")) && new File(new File(root, prefs.getString("previous", "none")), entry).isFile(); }
    String sha() { return prefs.getString("sha", ""); }
    static boolean safePath(String s) {
        if (s.isEmpty() || s.startsWith("/") || s.contains("\\") || s.contains("\u0000")) return false;
        for (String p : s.split("/", -1)) if (p.isEmpty() || p.equals(".") || p.equals("..")) return false;
        return true;
    }
    static void validate(String repo, String branch, String directory, String entry, int port) {
        if (!repo.matches("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+") || repo.contains("..")) throw new IllegalArgumentException("Use owner/repository.");
        if (branch.trim().isEmpty() || branch.contains("\n") || branch.length() > 250) throw new IllegalArgumentException("Enter a valid branch.");
        if ((!directory.isEmpty() && !safePath(directory)) || !safePath(entry)) throw new IllegalArgumentException("Use relative directory and entry paths without '..'.");
        if (port < 1024 || port > 65535) throw new IllegalArgumentException("Port must be 1024–65535.");
    }
    void save(String repo, String branch, String directory, String entry, int port, boolean spa, String token, String color, String name, boolean local, String tree, boolean hideStatus) throws Exception {
        name=ProjectStore.validateName(name);
        if(local){if(tree.isEmpty())throw new IllegalArgumentException("Choose a local folder first.");
            if(!safePath(entry))throw new IllegalArgumentException("Use a relative entry file.");
            if(port<1024||port>65535)throw new IllegalArgumentException("Port must be 1024–65535.");
        }else validate(repo, branch, directory, entry, port);
        String normalized=normalizeColor(color);
        String secret = encrypt(token);
        if (!prefs.edit().putString("repo", repo).putString("branch", branch).putString("directory", directory).putString("entry", entry).putInt("port", port).putBoolean("spa", spa).putString("token", secret).putString("statusColor",normalized).putString("name",name).putBoolean("local",local).putString("treeUri",tree).putBoolean("hideStatus",hideStatus).commit()) throw new java.io.IOException("Could not save settings.");
        this.repo=repo; this.branch=branch; this.directory=directory; this.entry=entry; this.port=port; this.spa=spa; this.statusColor=normalized; this.name=name;this.local=local;this.treeUri=tree;this.hideStatus=hideStatus;
    }
    private static SecretKey secretKey() throws Exception {
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore"); ks.load(null);
        if (!ks.containsAlias("locally.github")) {
            KeyGenerator g=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
            g.init(new KeyGenParameterSpec.Builder("locally.github",KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
            return g.generateKey();
        }
        return (SecretKey)ks.getKey("locally.github",null);
    }
    private static String encrypt(String token) throws Exception {
        if(token.isEmpty()) return "";
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE,secretKey());
        return Base64.encodeToString(c.getIV(),Base64.NO_WRAP)+":"+Base64.encodeToString(c.doFinal(token.getBytes(StandardCharsets.UTF_8)),Base64.NO_WRAP);
    }
    String token() throws Exception {
        String s=prefs.getString("token",""); if(s.isEmpty()) return "";
        String[] parts=s.split(":",2); Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE,secretKey(),new GCMParameterSpec(128,Base64.decode(parts[0],Base64.NO_WRAP)));
        return new String(c.doFinal(Base64.decode(parts[1],Base64.NO_WRAP)),StandardCharsets.UTF_8);
    }
    void rollback() throws Exception {
        if(!canRollback()) throw new IllegalStateException("No previous version.");
        String curr=prefs.getString("current",""), prev=prefs.getString("previous",""), sha=sha(), old=prefs.getString("previousSha","");
        long date=prefs.getLong("date",0), oldDate=prefs.getLong("previousDate",0);
        if(!prefs.edit().putString("current",prev).putString("previous",curr).putString("sha",old).putString("previousSha",sha).putLong("date",oldDate).putLong("previousDate",date).commit()) throw new java.io.IOException("Rollback could not be saved.");
    }
}
