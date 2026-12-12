package com.dacaller.app;

import static org.junit.Assert.*;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;

/** Tiny inspection fixtures, never model weights or a model-format parser. */
public final class ModelFileInspectorTest {
 private interface Action {void run()throws Exception;}
 private void failure(ModelFileInspector.Code code,Action action)throws Exception {
  try{action.run();fail("Expected "+code);}catch(ModelFileInspector.Failure e){assertEquals(code,e.code);}
 }
 @Test public void complete_eof_hashes_actual_bytes_and_header_is_only_a_prefix()throws Exception {
  byte[] data="abc".getBytes(StandardCharsets.US_ASCII);
  ModelFileInspector.Result r=ModelFileInspector.inspect(()->new ByteArrayInputStream(data),new ModelFileInspector.Cancellation());
  assertEquals(3,r.bytes);assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",r.sha256);assertFalse(r.ggufPrefix);
  r=ModelFileInspector.inspect(()->new ByteArrayInputStream(new byte[]{'G','G','U','F'}),new ModelFileInspector.Cancellation());
  assertEquals(4,r.bytes);assertTrue(r.ggufPrefix); // Four bytes cannot be a usable or validated model.
 }
 @Test public void prefix_and_digest_survive_small_stream_chunks()throws Exception {
  InputStream input=new ByteArrayInputStream("GGUF".getBytes(StandardCharsets.US_ASCII)){
   @Override public synchronized int read(byte[] b,int offset,int length){return super.read(b,offset,Math.min(1,length));}
  };
  ModelFileInspector.Result r=ModelFileInspector.inspect(()->input,new ModelFileInspector.Cancellation());assertTrue(r.ggufPrefix);assertEquals(4,r.bytes);
 }
 @Test public void exact_limit_is_accepted_and_one_more_byte_is_rejected()throws Exception {
  ModelFileInspector.Result r=ModelFileInspector.inspect(()->new ByteArrayInputStream(new byte[]{1,2,3}),new ModelFileInspector.Cancellation(),3);assertEquals(3,r.bytes);
  AtomicBoolean closed=new AtomicBoolean();InputStream extra=new ByteArrayInputStream(new byte[]{1,2,3,4}){@Override public void close(){closed.set(true);}};
  failure(ModelFileInspector.Code.TOO_LARGE,()->ModelFileInspector.inspect(()->extra,new ModelFileInspector.Cancellation(),3));assertTrue(closed.get());
 }
 @Test public void empty_null_and_broken_reads_never_return_a_digest()throws Exception {
  failure(ModelFileInspector.Code.EMPTY,()->ModelFileInspector.inspect(()->new ByteArrayInputStream(new byte[0]),new ModelFileInspector.Cancellation()));
  failure(ModelFileInspector.Code.READ,()->ModelFileInspector.inspect(()->null,new ModelFileInspector.Cancellation()));
  failure(ModelFileInspector.Code.READ,()->ModelFileInspector.inspect(()->{throw new IOException("Provider-private exception must not be displayed");},new ModelFileInspector.Cancellation()));
  InputStream invalid=new InputStream(){public int read(){return 0;}public int read(byte[] b,int o,int n){return -2;}};
  failure(ModelFileInspector.Code.READ,()->ModelFileInspector.inspect(()->invalid,new ModelFileInspector.Cancellation()));
 }
 @Test public void repeated_zero_reads_are_bounded_and_stream_is_closed()throws Exception {
  AtomicInteger count=new AtomicInteger();AtomicBoolean closed=new AtomicBoolean();
  InputStream stuck=new InputStream(){public int read(){return 0;}public int read(byte[] b,int o,int n){count.incrementAndGet();return 0;}public void close(){closed.set(true);}};
  failure(ModelFileInspector.Code.READ,()->ModelFileInspector.inspect(()->stuck,new ModelFileInspector.Cancellation()));assertEquals(9,count.get());assertTrue(closed.get());
 }
 @Test public void read_or_close_failure_after_partial_or_full_bytes_is_not_success()throws Exception {
  InputStream partial=new InputStream(){boolean first=true;public int read(){return 0;}public int read(byte[] b,int o,int n)throws IOException {if(first){first=false;b[o]=1;return 1;}throw new IOException("Read failed");}};
  failure(ModelFileInspector.Code.READ,()->ModelFileInspector.inspect(()->partial,new ModelFileInspector.Cancellation()));
  InputStream close=new ByteArrayInputStream(new byte[]{1}){@Override public void close()throws IOException{throw new IOException("Close failed");}};
  failure(ModelFileInspector.Code.READ,()->ModelFileInspector.inspect(()->close,new ModelFileInspector.Cancellation()));
 }
 @Test public void cancellation_before_open_never_touches_provider()throws Exception {
  ModelFileInspector.Cancellation c=new ModelFileInspector.Cancellation();c.request();AtomicBoolean opened=new AtomicBoolean();
  failure(ModelFileInspector.Code.CANCELLED,()->ModelFileInspector.inspect(()->{opened.set(true);return null;},c));assertFalse(opened.get());
 }
 @Test public void cancellation_during_provider_open_closes_returned_stream_without_reading()throws Exception {
  ModelFileInspector.Cancellation c=new ModelFileInspector.Cancellation();AtomicBoolean closed=new AtomicBoolean(),read=new AtomicBoolean();
  InputStream input=new ByteArrayInputStream(new byte[]{1}){@Override public synchronized int read(byte[] b,int o,int n){read.set(true);return super.read(b,o,n);}@Override public void close(){closed.set(true);}};
  failure(ModelFileInspector.Code.CANCELLED,()->ModelFileInspector.inspect(()->{c.request();return input;},c));assertTrue(closed.get());assertFalse(read.get());
 }
 @Test public void cancellation_can_unblock_actual_blocked_read_from_separate_worker()throws Exception {
  CountDownLatch reading=new CountDownLatch(1),closed=new CountDownLatch(1);ModelFileInspector.Cancellation c=new ModelFileInspector.Cancellation();
  InputStream input=new InputStream(){public int read()throws IOException {reading.countDown();try{if(!closed.await(5,TimeUnit.SECONDS))throw new IOException("Timed out");}catch(InterruptedException e){throw new IOException(e);}return -1;}public void close(){closed.countDown();}};
  ExecutorService worker=Executors.newSingleThreadExecutor(),canceller=Executors.newSingleThreadExecutor();
  try{
   Future<?> future=worker.submit(()->{try{ModelFileInspector.inspect(()->input,c);throw new AssertionError("Cancelled read succeeded");}catch(ModelFileInspector.Failure e){assertEquals(ModelFileInspector.Code.CANCELLED,e.code);}catch(IOException e){throw new AssertionError(e);}});
   assertTrue(reading.await(5,TimeUnit.SECONDS));c.request();canceller.submit(c::closeInput).get(5,TimeUnit.SECONDS);future.get(5,TimeUnit.SECONDS);
  }finally{closed.countDown();worker.shutdownNow();canceller.shutdownNow();}
 }
 @Test public void cancellation_at_close_or_eof_never_publishes_completed_hash()throws Exception {
  for(boolean duringClose:new boolean[]{false,true}){
   ModelFileInspector.Cancellation c=new ModelFileInspector.Cancellation();InputStream input=new ByteArrayInputStream(new byte[]{1}){
    @Override public synchronized int read(byte[] b,int o,int n){int read=super.read(b,o,n);if(read==-1&&!duringClose)c.request();return read;}
    @Override public void close(){if(duringClose)c.request();}
   };
   failure(ModelFileInspector.Code.CANCELLED,()->ModelFileInspector.inspect(()->input,c));
  }
 }
}
