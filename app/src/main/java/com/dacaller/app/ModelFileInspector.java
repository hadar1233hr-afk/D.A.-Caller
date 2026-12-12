package com.dacaller.app;

import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** Read-only inspection, never model import, format validation or readiness.
 * No filenames, provider metadata or caller-supplied hashes establish identity.
 * Only a complete successful EOF yields a digest. No bytes are retained. */
final class ModelFileInspector {
 enum Code { EMPTY, TOO_LARGE, READ, CANCELLED }
 static final class Failure extends IOException {
  final Code code;
  Failure(Code code){super("Local file inspection: "+code.name());this.code=code;}
 }
 interface Source { InputStream open()throws IOException; }
 static final class Result {
  final long bytes;final String sha256;final boolean ggufPrefix;
  Result(long bytes,String sha256,boolean ggufPrefix){this.bytes=bytes;this.sha256=sha256;this.ggufPrefix=ggufPrefix;}
 }
 /** request() is nonblocking and safe for the UI. closeInput() can block in a
  * provider and belongs on a separate cancellation executor, not the reader.
  * The Android adapter independently cancels its in-flight provider open. */
 static final class Cancellation {
  private boolean requested;private InputStream input;
  synchronized void request(){requested=true;}
  synchronized boolean requested(){return requested;}
  synchronized void check()throws Failure {if(requested)throw new Failure(Code.CANCELLED);}
  synchronized void attach(InputStream stream)throws Failure {check();input=stream;}
  synchronized void detach(){input=null;}
  void closeInput(){InputStream close;synchronized(this){close=input;}if(close!=null)try{close.close();}catch(IOException|RuntimeException ignored){}}
 }
 static Result inspect(Source source,Cancellation cancellation)throws IOException {
  return inspect(source,cancellation,ExternalModelStore.MAX_MODEL_BYTES);
 }
 static Result inspect(Source source,Cancellation cancellation,long limit)throws IOException {
  if(source==null||cancellation==null||limit<1||limit>ExternalModelStore.MAX_MODEL_BYTES)throw new IllegalArgumentException("Inspection dependencies/bound required");
  cancellation.check();MessageDigest digest;
  try{digest=MessageDigest.getInstance("SHA-256");}catch(NoSuchAlgorithmException impossible){throw new IllegalStateException(impossible);}
  long total=0;int prefixBytes=0,emptyReads=0;byte[] prefix=new byte[4],buffer=new byte[65536];
  try(InputStream input=source.open()){
   if(input==null)throw new Failure(Code.READ);
   cancellation.attach(input);
   try{
    while(true){
     cancellation.check();int maximum=(int)Math.min(buffer.length,limit-total+1);
     int count=input.read(buffer,0,maximum);
     cancellation.check();if(count==-1)break;
     if(count<0||count>maximum)throw new Failure(Code.READ);
     if(count==0){if(++emptyReads>8)throw new Failure(Code.READ);continue;}emptyReads=0;
     if(count>limit-total)throw new Failure(Code.TOO_LARGE);
     int keep=Math.min(count,4-prefixBytes);if(keep>0){System.arraycopy(buffer,0,prefix,prefixBytes,keep);prefixBytes+=keep;}
     digest.update(buffer,0,count);total+=count;
    }
    if(total==0)throw new Failure(Code.EMPTY);cancellation.check();
   }finally{cancellation.detach();}
  }catch(IOException|RuntimeException failure){
   cancellation.check();if(failure instanceof Failure)throw failure;throw new Failure(Code.READ);
  }
  // Close must also finish successfully before any digest becomes displayable.
  cancellation.check();StringBuilder hash=new StringBuilder(64);
  for(byte value:digest.digest())hash.append(Character.forDigit((value>>>4)&15,16)).append(Character.forDigit(value&15,16));
  return new Result(total,hash.toString(),prefixBytes==4&&prefix[0]=='G'&&prefix[1]=='G'&&prefix[2]=='U'&&prefix[3]=='F');
 }
}
