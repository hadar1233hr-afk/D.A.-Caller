package com.dacaller.app;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.os.Bundle;
import java.io.File;
import java.io.FileNotFoundException;

/** Test APK only: read-only, nonce-scoped tiny synthetic local documents. */
public final class ModelInspectionDocumentProvider extends ContentProvider {
 static final String AUTHORITY="com.dacaller.app.instrumentation.modelfixture";
 static File file(android.content.Context context,String nonce)throws FileNotFoundException {
  if(nonce==null||!nonce.matches("[a-f0-9]{32}"))throw new FileNotFoundException("Invalid owned fixture");
  return new File(context.getCacheDir(),"model-inspection-"+nonce+".bin");
 }
 @Override public boolean onCreate(){return true;}
 @Override public Bundle call(String method,String nonce,Bundle extras){
  try{
   File file=file(getContext(),nonce);Bundle result=new Bundle();
   if("new_abc".equals(method)){if(file.exists())throw new IllegalStateException("Owned fixture already exists");java.nio.file.Files.write(file.toPath(),new byte[]{'a','b','c'});}
   else if("prefix".equals(method)||"empty".equals(method)){if(!file.isFile()||file.length()>4)throw new IllegalStateException("Owned fixture missing");java.nio.file.Files.write(file.toPath(),"prefix".equals(method)?new byte[]{'G','G','U','F'}:new byte[0]);}
   else if("remove".equals(method)){if(file.exists()&&(!file.isFile()||file.length()>4||!file.delete()))throw new IllegalStateException("Owned fixture cleanup failed");}
   else throw new IllegalArgumentException("Unknown fixture phase");
   result.putBoolean("ok",true);return result;
  }catch(java.io.IOException e){throw new IllegalStateException("Owned fixture I/O failed");}
 }
 @Override public String getType(Uri uri){return "application/gguf";}
 @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException {
  if(!"r".equals(mode)||!AUTHORITY.equals(uri.getAuthority())||uri.getPathSegments().size()!=1)throw new FileNotFoundException("Unknown owned fixture");
  return ParcelFileDescriptor.open(file(getContext(),uri.getLastPathSegment()),ParcelFileDescriptor.MODE_READ_ONLY);
 }
 @Override public Cursor query(Uri uri,String[] p,String s,String[] a,String sort){MatrixCursor c=new MatrixCursor(new String[]{"_display_name","_size"});c.addRow(new Object[]{"misleading-model.gguf",9999999999L});return c;}
 @Override public Uri insert(Uri uri,ContentValues values){throw new UnsupportedOperationException();}
 @Override public int update(Uri uri,ContentValues values,String selection,String[] args){throw new UnsupportedOperationException();}
 @Override public int delete(Uri uri,String selection,String[] args){throw new UnsupportedOperationException();}
}
