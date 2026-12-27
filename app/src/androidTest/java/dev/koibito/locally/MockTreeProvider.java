package dev.koibito.locally;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract.Document;
import java.io.*;

/** Test APK only: provides a small SAF-like tree without requiring picker interaction. */
public class MockTreeProvider extends ContentProvider {
    @Override public boolean onCreate(){return true;}
    @Override public Cursor query(Uri uri,String[] projection,String s,String[] a,String sort){
        MatrixCursor c=new MatrixCursor(projection);
        if(uri.getPathSegments().contains("root")){
            if(uri.getPathSegments().contains("assets")) c.addRow(new Object[]{"css","main.css","text/css"});
            else {c.addRow(new Object[]{"html","index.html","text/html"});c.addRow(new Object[]{"assets","assets",Document.MIME_TYPE_DIR});}
        }
        return c;
    }
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
        try{
            File f=File.createTempFile("tree",".dat",getContext().getCacheDir());
            try(FileWriter w=new FileWriter(f)){w.write("html".equals(uri.getLastPathSegment())?"<!doctype html><title>Local smoke</title><link rel='stylesheet' href='assets/main.css'>":"body{color:red}");}
            ParcelFileDescriptor fd=ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_ONLY);f.delete();return fd;
        }catch(IOException e){throw new FileNotFoundException(e.toString());}
    }
    @Override public String getType(Uri uri){return null;}
    @Override public Uri insert(Uri uri,ContentValues v){throw new UnsupportedOperationException();}
    @Override public int delete(Uri uri,String s,String[] a){throw new UnsupportedOperationException();}
    @Override public int update(Uri uri,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
}
