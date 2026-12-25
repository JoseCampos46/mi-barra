package com.acapelagroup.android.tts;
import android.content.*; import android.database.*; import android.net.Uri; import android.os.ParcelFileDescriptor; import java.io.*;
public class Pdfs extends ContentProvider {
  public boolean onCreate(){return true;} public String getType(Uri u){return "application/pdf";}
  public Cursor query(Uri u,String[] p,String s,String[] a,String o){MatrixCursor c=new MatrixCursor(new String[]{"_display_name"});c.addRow(new Object[]{u.getLastPathSegment()});return c;}
  public ParcelFileDescriptor openFile(Uri u,String m) throws FileNotFoundException{ try{ File f=new File(getContext().getCacheDir(),u.getLastPathSegment()); InputStream i=getContext().getAssets().open(u.getLastPathSegment()); OutputStream o=new FileOutputStream(f); byte[] b=new byte[9999]; int n; while((n=i.read(b))>0)o.write(b,0,n); o.close(); return ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_ONLY);}catch(IOException e){throw new FileNotFoundException(""+e);} }
  public Uri insert(Uri u,ContentValues v){return null;} public int delete(Uri u,String s,String[] a){return 0;} public int update(Uri u,ContentValues v,String s,String[] a){return 0;}
}
