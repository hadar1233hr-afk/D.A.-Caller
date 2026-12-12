package com.dacaller.app;

import static org.junit.Assert.*;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** Actual private-file transactions with tiny synthetic storage fixtures only.
 * The fixture validator is deliberately not a GGUF/ONNX parser. No model engine,
 * inference, SAF, Android filesystem or8GB-device result is established here. */
public class ExternalModelStoreTest {
 @Rule public TemporaryFolder temporary=new TemporaryFolder();
 private File root;private ExternalModelStore store;
 private final Map<String,byte[]> data=new LinkedHashMap<>();
 private final ExternalModelStore.FormatValidator validator=(artifact,file)->{
  if(!new String(Files.readAllBytes(file.toPath()),StandardCharsets.UTF_8).startsWith("STORAGE-FIXTURE:"))throw new IOException("Synthetic format rejected");
 };
 private final ExternalModelStore.AtomicMove atomic=(from,to)->Files.move(from,to,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
 @Before public void setUp()throws Exception {root=temporary.newFolder("private-models");store=new ExternalModelStore(root,validator);}
 private static String hash(byte[] bytes)throws Exception {
  byte[] digest=MessageDigest.getInstance("SHA-256").digest(bytes);StringBuilder value=new StringBuilder();
  for(byte b:digest)value.append(Character.forDigit((b>>>4)&15,16)).append(Character.forDigit(b&15,16));return value.toString();
 }
 private ExternalModelStore.Spec spec(ExternalModelStore.Slot slot,String id,String... parts)throws Exception {
  ArrayList<ExternalModelStore.Artifact> artifacts=new ArrayList<>();
  for(String part:parts){byte[] bytes=("STORAGE-FIXTURE:"+id+":"+part).getBytes(StandardCharsets.UTF_8);data.put(part,bytes);artifacts.add(new ExternalModelStore.Artifact(part,"unit-fixture",bytes.length,hash(bytes)));}
  return new ExternalModelStore.Spec(slot,id,"MIT","https://example.invalid/storage-fixture","Synthetic test attribution; not a real model",artifacts);
 }
 private ExternalModelStore.Result put(ExternalModelStore.Spec spec)throws Exception {return put(store,spec,new ExternalModelStore.Transfer());}
 private ExternalModelStore.Result put(ExternalModelStore into,ExternalModelStore.Spec spec,ExternalModelStore.Transfer transfer)throws Exception {
  return into.importModel(spec,into.selectedGeneration(spec.slot),ExternalModelStore.LicenseReceipt.confirmed(spec),a->new ByteArrayInputStream(data.get(a.id)),transfer);
 }
 private void failure(ExternalModelStore.Code code,Action action)throws Exception {
  try{action.run();fail("Expected "+code);}catch(ExternalModelStore.Failure actual){assertEquals(code,actual.code);}
 }
 private interface Action {void run()throws Exception;}
 private void unchanged(ExternalModelStore.Stored expected,Map<String,byte[]> original)throws Exception {
  ExternalModelStore.Stored reopened=new ExternalModelStore(root,validator).selected(expected.spec.slot);
  assertEquals(expected.generation,reopened.generation);
  for(String id:original.keySet())assertArrayEquals(original.get(id),Files.readAllBytes(reopened.files.get(id).toPath()));
 }
 private Map<String,byte[]> captured(ExternalModelStore.Stored stored)throws Exception {
  Map<String,byte[]> result=new LinkedHashMap<>();for(Map.Entry<String,File> file:stored.files.entrySet())result.put(file.getKey(),Files.readAllBytes(file.getValue().toPath()));return result;
 }
 @Test public void both_slots_are_optional_and_no_engine_readiness_is_inferred()throws Exception {
  assertNull(store.selected(ExternalModelStore.Slot.AI));assertNull(store.selected(ExternalModelStore.Slot.STT));
  ExternalModelStore.Stored selected=put(spec(ExternalModelStore.Slot.AI,"first","weights")).stored;
  assertEquals("STORED_HASH_VERIFIED_ENGINE_UNAVAILABLE",selected.state);
 }
 @Test public void all_artifacts_hashes_license_and_selection_survive_reopen()throws Exception {
  ExternalModelStore.Spec spec=spec(ExternalModelStore.Slot.STT,"speech","encoder","tokens","decoder","joiner");
  ExternalModelStore.Result result=put(spec);assertFalse(result.cleanupPending);assertEquals(spec.fingerprint,result.stored.spec.fingerprint);
  unchanged(result.stored,captured(result.stored));assertEquals("MIT",result.stored.spec.license);
  for(ExternalModelStore.Artifact a:spec.artifacts)assertEquals(a.sha256,hash(Files.readAllBytes(result.stored.files.get(a.id).toPath())));
 }
 @Test public void replacement_changes_generation_and_preserves_other_slot_and_unrelated_data()throws Exception {
  ExternalModelStore.Stored ai=put(spec(ExternalModelStore.Slot.AI,"ai","weights")).stored;Map<String,byte[]> aiBytes=captured(ai);
  ExternalModelStore.Stored old=put(spec(ExternalModelStore.Slot.STT,"old","tokens")).stored;
  Path unrelated=root.toPath().resolve("user-sentinel");Files.write(unrelated,new byte[]{1,2,3});
  ExternalModelStore.Stored next=put(spec(ExternalModelStore.Slot.STT,"new","tokens")).stored;
  assertNotEquals(old.generation,next.generation);assertFalse(old.files.get("tokens").exists());unchanged(ai,aiBytes);assertArrayEquals(new byte[]{1,2,3},Files.readAllBytes(unrelated));
 }
 @Test public void license_receipt_is_bound_to_exact_reviewed_spec_before_opening_any_source()throws Exception {
  ExternalModelStore.Spec a=spec(ExternalModelStore.Slot.AI,"a","weights"),b=spec(ExternalModelStore.Slot.AI,"b","weights");AtomicInteger opened=new AtomicInteger();
  failure(ExternalModelStore.Code.LICENSE,()->store.importModel(b,store.selectedGeneration(b.slot),ExternalModelStore.LicenseReceipt.confirmed(a),x->{opened.incrementAndGet();return null;},new ExternalModelStore.Transfer()));
  failure(ExternalModelStore.Code.LICENSE,()->store.importModel(b,store.selectedGeneration(b.slot),null,x->{opened.incrementAndGet();return null;},new ExternalModelStore.Transfer()));assertEquals(0,opened.get());
 }
 @Test public void spec_has_bounded_immutable_unique_artifacts_and_https_license_source()throws Exception {
  ExternalModelStore.Spec valid=spec(ExternalModelStore.Slot.AI,"good","weights");ExternalModelStore.Artifact artifact=valid.artifacts.get(0);
  for(String id:new String[]{"../escape","a/b","", "a..b"})try{new ExternalModelStore.Artifact(id,"unit-fixture",1,artifact.sha256);fail(id);}catch(IllegalArgumentException expected){}
  for(String license:new String[]{"unknown",""})try{new ExternalModelStore.Spec(valid.slot,"good",license,valid.source,valid.attribution,valid.artifacts);fail();}catch(IllegalArgumentException expected){}
  for(String source:new String[]{"http://example.invalid/model","https://secret@example.invalid/model","file:/tmp/model"})try{new ExternalModelStore.Spec(valid.slot,"good","MIT",source,valid.attribution,valid.artifacts);fail();}catch(IllegalArgumentException expected){}
  try{new ExternalModelStore.Spec(valid.slot,"good","MIT",valid.source,valid.attribution,Arrays.asList(artifact,artifact));fail();}catch(IllegalArgumentException expected){}
  try{valid.artifacts.clear();fail();}catch(UnsupportedOperationException expected){}
  ExternalModelStore.Artifact huge=new ExternalModelStore.Artifact("huge","unit-fixture",ExternalModelStore.MAX_MODEL_BYTES,artifact.sha256);
  try{new ExternalModelStore.Spec(valid.slot,"good","MIT",valid.source,valid.attribution,Arrays.asList(huge,artifact));fail();}catch(IllegalArgumentException expected){}
 }
 @Test public void short_long_empty_and_wrong_hash_streams_preserve_actual_prior_bytes()throws Exception {
  ExternalModelStore.Stored old=put(spec(ExternalModelStore.Slot.AI,"old","weights")).stored;Map<String,byte[]> before=captured(old);
  ExternalModelStore.Spec next=spec(ExternalModelStore.Slot.AI,"next","weights");byte[] bytes=data.get("weights");
  for(int delta:new int[]{-1,1,-bytes.length,0}){
   byte[] changed=Arrays.copyOf(bytes,bytes.length+delta);if(delta==0)changed[changed.length-1]^=1;
   failure(delta==0?ExternalModelStore.Code.HASH:ExternalModelStore.Code.SIZE,()->store.importModel(next,store.selectedGeneration(next.slot),ExternalModelStore.LicenseReceipt.confirmed(next),a->new ByteArrayInputStream(changed),new ExternalModelStore.Transfer()));unchanged(old,before);
  }
 }
 @Test public void every_artifact_is_validated_before_selection_and_failed_bundle_keeps_prior()throws Exception {
  ExternalModelStore.Stored old=put(spec(ExternalModelStore.Slot.STT,"old","tokens")).stored;Map<String,byte[]> before=captured(old);AtomicInteger checked=new AtomicInteger();
  ExternalModelStore.Spec next=spec(ExternalModelStore.Slot.STT,"next","encoder","tokens");
  ExternalModelStore failing=new ExternalModelStore(root,(a,f)->{checked.incrementAndGet();if(a.id.equals("tokens"))throw new IOException("Synthetic unsupported format");});
  failure(ExternalModelStore.Code.FORMAT,()->put(failing,next,new ExternalModelStore.Transfer()));assertEquals(2,checked.get());unchanged(old,before);
 }
 @Test public void validator_cannot_mutate_bytes_after_the_stream_hash_check()throws Exception {
  ExternalModelStore.Stored old=put(spec(ExternalModelStore.Slot.AI,"old","weights")).stored;Map<String,byte[]> before=captured(old);
  ExternalModelStore.Spec next=spec(ExternalModelStore.Slot.AI,"next","weights");
  ExternalModelStore changing=new ExternalModelStore(root,(a,f)->Files.write(f.toPath(),new byte[]{1}));
  failure(ExternalModelStore.Code.HASH,()->put(changing,next,new ExternalModelStore.Transfer()));unchanged(old,before);
 }
 @Test public void insufficient_initial_space_never_opens_source()throws Exception {
  ExternalModelStore.Spec next=spec(ExternalModelStore.Slot.AI,"next","weights");AtomicInteger opened=new AtomicInteger();
  ExternalModelStore full=new ExternalModelStore(root,validator,f->ExternalModelStore.RESERVE_BYTES,atomic);
  failure(ExternalModelStore.Code.DISK,()->full.importModel(next,full.selectedGeneration(next.slot),ExternalModelStore.LicenseReceipt.confirmed(next),a->{opened.incrementAndGet();return null;},new ExternalModelStore.Transfer()));assertEquals(0,opened.get());assertNull(store.selected(next.slot));
 }
 @Test public void space_exhaustion_during_stream_preserves_prior_selection()throws Exception {
  ExternalModelStore.Stored old=put(spec(ExternalModelStore.Slot.AI,"old","weights")).stored;Map<String,byte[]> before=captured(old);
  byte[] large=new byte[150000];Arrays.fill(large,(byte)'x');data.put("large",large);AtomicInteger checks=new AtomicInteger();
  ExternalModelStore.Spec next=new ExternalModelStore.Spec(ExternalModelStore.Slot.AI,"large","MIT","https://example.invalid/large","Synthetic fixture",Collections.singletonList(new ExternalModelStore.Artifact("large","unit-fixture",large.length,hash(large))));
  ExternalModelStore full=new ExternalModelStore(root,validator,f->checks.incrementAndGet()<3?Long.MAX_VALUE:ExternalModelStore.RESERVE_BYTES-1,atomic);
  failure(ExternalModelStore.Code.DISK,()->put(full,next,new ExternalModelStore.Transfer()));unchanged(old,before);
 }
 @Test public void pre_cancel_and_cancellation_after_validation_do_not_publish()throws Exception {
  ExternalModelStore.Stored old=put(spec(ExternalModelStore.Slot.AI,"old","weights")).stored;Map<String,byte[]> before=captured(old);ExternalModelStore.Spec next=spec(ExternalModelStore.Slot.AI,"next","weights");
  ExternalModelStore.Transfer beforeOpen=new ExternalModelStore.Transfer();assertTrue(beforeOpen.cancel());failure(ExternalModelStore.Code.CANCELLED,()->put(store,next,beforeOpen));unchanged(old,before);
  ExternalModelStore.Transfer afterValidation=new ExternalModelStore.Transfer();ExternalModelStore cancelled=new ExternalModelStore(root,(a,f)->afterValidation.cancel());
  failure(ExternalModelStore.Code.CANCELLED,()->put(cancelled,next,afterValidation));unchanged(old,before);
 }
 @Test public void cancellation_closes_blocked_stream_and_releases_store_lock()throws Exception {
  ExternalModelStore.Stored old=put(spec(ExternalModelStore.Slot.AI,"old","weights")).stored;Map<String,byte[]> before=captured(old);ExternalModelStore.Spec next=spec(ExternalModelStore.Slot.AI,"next","weights");
  CountDownLatch entered=new CountDownLatch(1),closed=new CountDownLatch(1);ExternalModelStore.Transfer transfer=new ExternalModelStore.Transfer();ExecutorService worker=Executors.newSingleThreadExecutor();
  InputStream blocked=new InputStream(){
   public int read()throws IOException {entered.countDown();try{if(!closed.await(5,TimeUnit.SECONDS))throw new IOException("Fixture wait expired");}catch(InterruptedException e){Thread.currentThread().interrupt();}throw new IOException("Fixture closed");}
   public int read(byte[] b,int off,int len)throws IOException {return read();}
   public void close(){closed.countDown();}
  };
  try{
   Future<?> result=worker.submit(()->{try{store.importModel(next,store.selectedGeneration(next.slot),ExternalModelStore.LicenseReceipt.confirmed(next),a->blocked,transfer);throw new AssertionError("Cancelled import published");}catch(ExternalModelStore.Failure e){assertEquals(ExternalModelStore.Code.CANCELLED,e.code);}catch(IOException e){throw new AssertionError(e);}});
   assertTrue(entered.await(5,TimeUnit.SECONDS));assertTrue(transfer.cancel());result.get(5,TimeUnit.SECONDS);unchanged(old,before);
  }finally{closed.countDown();worker.shutdownNow();}
 }
 @Test public void cancellation_linearizes_after_a_commit_already_in_progress()throws Exception {
  ExternalModelStore.Spec next=spec(ExternalModelStore.Slot.AI,"next","weights");ExternalModelStore.Transfer transfer=new ExternalModelStore.Transfer();
  CountDownLatch entered=new CountDownLatch(1),allow=new CountDownLatch(1),cancelStarted=new CountDownLatch(1);ExecutorService workers=Executors.newFixedThreadPool(2);
  ExternalModelStore paused=new ExternalModelStore(root,validator,File::getUsableSpace,(from,to)->{
   if(to.getFileName().toString().equals("current")){entered.countDown();try{if(!allow.await(5,TimeUnit.SECONDS))throw new IOException("Fixture wait expired");}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IOException(e);}}atomic.replace(from,to);
  });
  try{
   Future<ExternalModelStore.Result> imported=workers.submit(()->put(paused,next,transfer));assertTrue(entered.await(5,TimeUnit.SECONDS));
   Future<Boolean> cancelled=workers.submit(()->{cancelStarted.countDown();return transfer.cancel();});assertTrue(cancelStarted.await(5,TimeUnit.SECONDS));assertFalse(cancelled.isDone());allow.countDown();
   ExternalModelStore.Result result=imported.get(5,TimeUnit.SECONDS);assertFalse(cancelled.get(5,TimeUnit.SECONDS));assertTrue(transfer.selectionMayHaveChanged());assertEquals(result.stored.generation,store.selected(next.slot).generation);
  }finally{allow.countDown();workers.shutdownNow();}
 }
 @Test public void same_transfer_cannot_be_reused_after_commit_or_failure()throws Exception {
  ExternalModelStore.Spec next=spec(ExternalModelStore.Slot.AI,"next","weights");ExternalModelStore.Transfer transfer=new ExternalModelStore.Transfer();put(store,next,transfer);assertFalse(transfer.cancel());
  try{put(store,next,transfer);fail();}catch(IllegalArgumentException expected){}
 }
 @Test public void failure_at_each_atomic_publication_boundary_preserves_prior_bytes()throws Exception {
  ExternalModelStore.Stored old=put(spec(ExternalModelStore.Slot.AI,"old","weights")).stored;Map<String,byte[]> before=captured(old);ExternalModelStore.Spec next=spec(ExternalModelStore.Slot.AI,"next","weights");
  for(boolean pointer:new boolean[]{false,true}){
   ExternalModelStore broken=new ExternalModelStore(root,validator,File::getUsableSpace,(from,to)->{
    if(pointer==to.getFileName().toString().equals("current"))throw new AtomicMoveNotSupportedException("synthetic","synthetic","No fallback permitted");atomic.replace(from,to);
   });
   try{put(broken,next,new ExternalModelStore.Transfer());fail();}catch(AtomicMoveNotSupportedException expected){}unchanged(old,before);
  }
 }
 @Test public void uncertain_rename_outcome_never_deletes_a_possibly_selected_generation()throws Exception {
  ExternalModelStore.Stored old=put(spec(ExternalModelStore.Slot.AI,"old","weights")).stored;ExternalModelStore.Spec next=spec(ExternalModelStore.Slot.AI,"next","weights");ExternalModelStore.Transfer transfer=new ExternalModelStore.Transfer();
  ExternalModelStore uncertain=new ExternalModelStore(root,validator,File::getUsableSpace,(from,to)->{atomic.replace(from,to);if(to.getFileName().toString().equals("current"))throw new IOException("Synthetic uncertain post-rename outcome");});
  try{put(uncertain,next,transfer);fail();}catch(IOException expected){}
  assertTrue(transfer.selectionMayHaveChanged());assertFalse(transfer.cancel());assertEquals(next.fingerprint,store.selected(next.slot).spec.fingerprint);assertTrue(old.files.get("weights").isFile());
 }
 @Test public void unchecked_post_rename_failure_also_retains_the_selected_payload()throws Exception {
  ExternalModelStore.Stored old=put(spec(ExternalModelStore.Slot.AI,"old","weights")).stored;ExternalModelStore.Spec next=spec(ExternalModelStore.Slot.AI,"next","weights");ExternalModelStore.Transfer transfer=new ExternalModelStore.Transfer();
  ExternalModelStore broken=new ExternalModelStore(root,validator,File::getUsableSpace,(from,to)->{atomic.replace(from,to);if(to.getFileName().toString().equals("current"))throw new IllegalStateException("Synthetic unchecked post-rename failure");});
  try{put(broken,next,transfer);fail();}catch(IllegalStateException expected){}
  assertTrue(transfer.selectionMayHaveChanged());assertFalse(transfer.cancel());assertEquals(next.fingerprint,store.selected(next.slot).spec.fingerprint);assertTrue(old.files.get("weights").isFile());
 }
 @Test public void whole_bundle_is_reaudited_after_every_validator_has_finished()throws Exception {
  ExternalModelStore.Stored old=put(spec(ExternalModelStore.Slot.STT,"old","tokens")).stored;Map<String,byte[]> before=captured(old);ExternalModelStore.Spec next=spec(ExternalModelStore.Slot.STT,"next","encoder","tokens");
  for(boolean extra:new boolean[]{false,true}){
   ExternalModelStore mutating=new ExternalModelStore(root,(a,f)->{if(a.id.equals("tokens"))Files.write(f.toPath().getParent().resolve(extra?"unexpected":"p-0"),new byte[]{1});});
   failure(ExternalModelStore.Code.CORRUPT,()->put(mutating,next,new ExternalModelStore.Transfer()));unchanged(old,before);
  }
 }
 @Test public void no_op_publication_never_deletes_the_prior_selection()throws Exception {
  ExternalModelStore.Stored old=put(spec(ExternalModelStore.Slot.AI,"old","weights")).stored;Map<String,byte[]> before=captured(old);ExternalModelStore.Spec next=spec(ExternalModelStore.Slot.AI,"next","weights");
  ExternalModelStore noPointer=new ExternalModelStore(root,validator,File::getUsableSpace,(from,to)->{if(!to.getFileName().toString().equals("current"))atomic.replace(from,to);});
  failure(ExternalModelStore.Code.STORAGE,()->put(noPointer,next,new ExternalModelStore.Transfer()));unchanged(old,before);
  failure(ExternalModelStore.Code.STORAGE,()->noPointer.delete(next.slot,old.generation));unchanged(old,before);
  ExternalModelStore noGeneration=new ExternalModelStore(root,validator,File::getUsableSpace,(from,to)->{});
  failure(ExternalModelStore.Code.CORRUPT,()->put(noGeneration,next,new ExternalModelStore.Transfer()));unchanged(old,before);
 }
 @Test public void validators_cannot_make_later_writes_follow_a_preexisting_symlink()throws Exception {
  ExternalModelStore.Stored old=put(spec(ExternalModelStore.Slot.STT,"old","tokens")).stored;Map<String,byte[]> before=captured(old);ExternalModelStore.Spec next=spec(ExternalModelStore.Slot.STT,"next","encoder","tokens");
  Path sentinel=temporary.newFile("outside-model-store").toPath();Files.write(sentinel,new byte[]{7,8,9});
  for(String name:new String[]{"p-1","model.meta"}){
   ExternalModelStore poison=new ExternalModelStore(root,(a,f)->{if(a.id.equals("encoder"))Files.createSymbolicLink(f.toPath().getParent().resolve(name),sentinel);});
   try{put(poison,next,new ExternalModelStore.Transfer());fail();}catch(IOException expected){}
   assertArrayEquals(new byte[]{7,8,9},Files.readAllBytes(sentinel));unchanged(old,before);
  }
 }
 @Test public void stale_delete_receipt_cannot_remove_even_an_identical_replacement()throws Exception {
  ExternalModelStore.Spec next=spec(ExternalModelStore.Slot.AI,"next","weights");ExternalModelStore.Stored old=put(next).stored,replacement=put(next).stored;
  assertNotEquals(old.generation,replacement.generation);failure(ExternalModelStore.Code.STALE,()->store.delete(next.slot,old.generation));assertEquals(replacement.generation,store.selected(next.slot).generation);
  failure(ExternalModelStore.Code.STALE,()->store.delete(next.slot,null));
 }
 @Test public void empty_import_confirmation_cannot_overwrite_a_later_selection()throws Exception {
  ExternalModelStore.Spec next=spec(ExternalModelStore.Slot.AI,"next","weights");
  String displayedEmpty=store.selectedGeneration(next.slot);assertNull(displayedEmpty);
  ExternalModelStore other=new ExternalModelStore(root,validator);
  ExternalModelStore.Stored intervening=put(other,next,new ExternalModelStore.Transfer()).stored;Map<String,byte[]> original=captured(intervening);AtomicInteger opened=new AtomicInteger();
  failure(ExternalModelStore.Code.STALE,()->store.importModel(next,displayedEmpty,ExternalModelStore.LicenseReceipt.confirmed(next),a->{opened.incrementAndGet();return null;},new ExternalModelStore.Transfer()));
  assertEquals(0,opened.get());unchanged(intervening,original);
 }
 @Test public void import_confirmation_is_stale_even_after_an_identical_replacement()throws Exception {
  ExternalModelStore.Spec model=spec(ExternalModelStore.Slot.AI,"model","weights");ExternalModelStore.Stored displayed=put(model).stored;
  ExternalModelStore.Stored intervening=put(new ExternalModelStore(root,validator),model,new ExternalModelStore.Transfer()).stored;
  assertNotEquals(displayed.generation,intervening.generation);Map<String,byte[]> original=captured(intervening);AtomicInteger opened=new AtomicInteger();
  ExternalModelStore.Spec next=spec(ExternalModelStore.Slot.AI,"next","weights");
  failure(ExternalModelStore.Code.STALE,()->store.importModel(next,displayed.generation,ExternalModelStore.LicenseReceipt.confirmed(next),a->{opened.incrementAndGet();return null;},new ExternalModelStore.Transfer()));
  assertEquals(0,opened.get());unchanged(intervening,original);
  ExternalModelStore.Result confirmed=store.importModel(next,intervening.generation,ExternalModelStore.LicenseReceipt.confirmed(next),a->new ByteArrayInputStream(data.get(a.id)),new ExternalModelStore.Transfer());
  assertEquals(next.fingerprint,confirmed.stored.spec.fingerprint);assertFalse(intervening.files.get("weights").exists());
 }
 @Test public void deleted_or_invalid_expected_selection_never_opens_an_import_source()throws Exception {
  ExternalModelStore.Stored otherSlot=put(spec(ExternalModelStore.Slot.STT,"speech","tokens")).stored;Map<String,byte[]> otherBytes=captured(otherSlot);
  ExternalModelStore.Spec model=spec(ExternalModelStore.Slot.AI,"model","weights");ExternalModelStore.Stored displayed=put(model).stored;
  new ExternalModelStore(root,validator).delete(model.slot,displayed.generation);AtomicInteger opened=new AtomicInteger();
  ExternalModelStore.Source source=a->{opened.incrementAndGet();return null;};
  failure(ExternalModelStore.Code.STALE,()->store.importModel(model,displayed.generation,ExternalModelStore.LicenseReceipt.confirmed(model),source,new ExternalModelStore.Transfer()));
  try{store.importModel(model,"../other",ExternalModelStore.LicenseReceipt.confirmed(model),source,new ExternalModelStore.Transfer());fail();}catch(IllegalArgumentException expected){}
  assertEquals(0,opened.get());assertNull(store.selected(model.slot));unchanged(otherSlot,otherBytes);
 }
 @Test public void scoped_delete_tombstone_survives_reopen_without_touching_other_slot()throws Exception {
  ExternalModelStore.Stored ai=put(spec(ExternalModelStore.Slot.AI,"ai","weights")).stored;ExternalModelStore.Stored speech=put(spec(ExternalModelStore.Slot.STT,"speech","tokens")).stored;Map<String,byte[]> speechBytes=captured(speech);
  ExternalModelStore.Result deleted=store.delete(ExternalModelStore.Slot.AI,ai.generation);assertNull(deleted.stored);assertFalse(deleted.cleanupPending);assertNull(new ExternalModelStore(root,validator).selected(ExternalModelStore.Slot.AI));unchanged(speech,speechBytes);
 }
 @Test public void corrupt_payload_remains_detected_and_can_be_explicitly_deleted_or_replaced()throws Exception {
  ExternalModelStore.Spec model=spec(ExternalModelStore.Slot.AI,"model","weights");ExternalModelStore.Stored old=put(model).stored;Files.write(old.files.get("weights").toPath(),new byte[]{0});
  failure(ExternalModelStore.Code.CORRUPT,()->store.selected(model.slot));assertEquals(old.generation,store.selectedGeneration(model.slot));
  assertFalse(store.delete(model.slot,old.generation).cleanupPending);assertNull(store.selected(model.slot));
  ExternalModelStore.Stored second=put(model).stored;Files.write(second.files.get("weights").toPath(),new byte[]{0});assertEquals(model.fingerprint,put(model).stored.spec.fingerprint);
 }
 @Test public void corrupt_or_trailing_selection_metadata_is_never_guessed_or_deleted()throws Exception {
  ExternalModelStore.Stored old=put(spec(ExternalModelStore.Slot.AI,"old","weights")).stored;Path pointer=root.toPath().resolve("ai/current");byte[] original=Files.readAllBytes(pointer);Path payload=old.files.get("weights").toPath();
  for(String value:new String[]{"../other\n",new String(original,StandardCharsets.US_ASCII)+"extra","EMPTY\nextra"}){
   Files.write(pointer,value.getBytes(StandardCharsets.US_ASCII));failure(ExternalModelStore.Code.CORRUPT,()->store.selected(ExternalModelStore.Slot.AI));assertTrue(Files.exists(payload));
  }
  Files.write(pointer,original);Path meta=payload.getParent().resolve("model.meta");Files.write(meta,new byte[]{1},java.nio.file.StandardOpenOption.APPEND);failure(ExternalModelStore.Code.CORRUPT,()->store.selected(ExternalModelStore.Slot.AI));assertTrue(Files.exists(payload));
 }
 @Test public void separate_instances_cannot_overlap_an_import_transaction()throws Exception {
  ExternalModelStore.Spec next=spec(ExternalModelStore.Slot.AI,"next","weights");ExternalModelStore second=new ExternalModelStore(root,validator);AtomicBoolean busy=new AtomicBoolean();
  store.importModel(next,store.selectedGeneration(next.slot),ExternalModelStore.LicenseReceipt.confirmed(next),a->{try{second.selected(next.slot);fail();}catch(ExternalModelStore.Failure expected){assertEquals(ExternalModelStore.Code.BUSY,expected.code);busy.set(true);}return new ByteArrayInputStream(data.get(a.id));},new ExternalModelStore.Transfer());
  assertTrue(busy.get());assertEquals(next.fingerprint,second.selected(next.slot).spec.fingerprint);
 }
 @Test public void recovery_removes_only_strictly_owned_staging_and_preserves_unknown_entries()throws Exception {
  ExternalModelStore.Stored selected=put(spec(ExternalModelStore.Slot.AI,"selected","weights")).stored;Map<String,byte[]> before=captured(selected);Path ai=root.toPath().resolve("ai"),stage=ai.resolve("stage-00000000000000000000000000000000");Files.createDirectory(stage);Files.write(stage.resolve("p-0"),new byte[]{1});
  Path unknown=ai.resolve("user-document");Files.write(unknown,new byte[]{2});assertEquals(1,store.recoverStaging());assertTrue(Files.exists(unknown));unchanged(selected,before);
  Files.createDirectory(stage);Files.write(stage.resolve("p-0"),new byte[]{1});Files.write(stage.resolve("unrecognized"),new byte[]{3});failure(ExternalModelStore.Code.STORAGE,()->store.recoverStaging());assertTrue(Files.exists(stage.resolve("p-0")));unchanged(selected,before);
 }
}
