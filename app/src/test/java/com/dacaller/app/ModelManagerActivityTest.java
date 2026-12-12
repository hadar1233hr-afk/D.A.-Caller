package com.dacaller.app;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ProviderInfo;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileNotFoundException;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.LooperMode;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowContentResolver;

@RunWith(RobolectricTestRunner.class) @Config(sdk=33) @GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public final class ModelManagerActivityTest {
 private Context app;private SharedPreferences prefs;private File file;private Provider provider;
 private static final Uri DOCUMENT=Uri.parse("content://fixture.models/chosen");
 public static final class Provider extends ContentProvider {
  File file;final AtomicInteger opens=new AtomicInteger();
  @Override public boolean onCreate(){return true;}
  @Override public String getType(Uri u){return "application/gguf";}
  @Override public ParcelFileDescriptor openFile(Uri u,String mode)throws FileNotFoundException{assertEquals("r",mode);opens.incrementAndGet();return ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY);}
  @Override public Cursor query(Uri u,String[] p,String s,String[] a,String sort){MatrixCursor c=new MatrixCursor(new String[]{"_display_name","_size"});c.addRow(new Object[]{"misleading.GGUF",9999999999L});return c;}
  @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
  @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
  @Override public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
 }
 @Before public void setup()throws Exception {
  app=RuntimeEnvironment.getApplication();prefs=app.getSharedPreferences("da_caller",Context.MODE_PRIVATE);prefs.edit().clear().putString("language","en").putString("note_111","preserve").commit();
  File models=new File(app.getNoBackupFilesDir(),"models");if(models.exists())try(java.util.stream.Stream<java.nio.file.Path> paths=Files.walk(models.toPath())){for(java.nio.file.Path p:paths.sorted(java.util.Comparator.reverseOrder()).toArray(java.nio.file.Path[]::new))Files.delete(p);}
  file=File.createTempFile("inspection-fixture",".bin",app.getCacheDir());Files.write(file.toPath(),new byte[]{'a','b','c'});
  provider=new Provider();provider.file=file;ProviderInfo info=new ProviderInfo();info.authority="fixture.models";provider.attachInfo(app,info);ShadowContentResolver.registerProviderInternal(info.authority,provider);
 }
 private TextView status(ModelManagerActivity a){return a.getWindow().getDecorView().findViewWithTag("model-center-status");}
 private Button button(ModelManagerActivity a,String tag){return a.getWindow().getDecorView().findViewWithTag(tag);}
 private void waitFor(ModelManagerActivity a,String text)throws Exception {
  long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(10);
  do{shadowOf(Looper.getMainLooper()).idle();if(status(a).getText().toString().contains(text))return;Thread.sleep(10);}while(System.nanoTime()<end);
  fail("Expected status "+text+", actual "+status(a).getText());
 }
 private ActivityController<ModelManagerActivity> open()throws Exception {ActivityController<ModelManagerActivity> c=Robolectric.buildActivity(ModelManagerActivity.class).setup().visible();waitFor(c.get(),"You can inspect");return c;}
 private int pick(ModelManagerActivity a){assertTrue(button(a,"model-center-inspect").performClick());org.robolectric.shadows.ShadowActivity.IntentForResult picked=shadowOf(a).getNextStartedActivityForResult();assertNotNull(picked);Intent launched=shadowOf(a).getNextStartedActivity();assertNotNull(launched);assertTrue(picked.intent.filterEquals(launched));return picked.requestCode;}
 @Test public void optional_empty_slots_and_picker_contract_preserve_preferences_without_auto_launch()throws Exception {
  Map<String,?> before=prefs.getAll();
  try(ActivityController<ModelManagerActivity> c=open()){
   ModelManagerActivity a=c.get();assertNull(shadowOf(a).getNextStartedActivity());
   for(String slot:Arrays.asList("AI","STT")){TextView label=a.getWindow().getDecorView().findViewWithTag("model-slot-state-"+slot);assertEquals("No stored model",label.getText().toString());assertNull(a.getWindow().getDecorView().findViewWithTag("model-delete-"+slot));}
   button(a,"model-center-inspect").performClick();org.robolectric.shadows.ShadowActivity.IntentForResult picked=shadowOf(a).getNextStartedActivityForResult();Intent intent=picked.intent;
   assertEquals(Intent.ACTION_OPEN_DOCUMENT,intent.getAction());assertEquals("*/*",intent.getType());assertTrue(intent.hasCategory(Intent.CATEGORY_OPENABLE));assertTrue(intent.getBooleanExtra(Intent.EXTRA_LOCAL_ONLY,false));
   assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION,intent.getFlags());assertNull(intent.getData());
   a.onActivityResult(picked.requestCode,Activity.RESULT_CANCELED,null);assertTrue(status(a).getText().toString().contains("cancelled"));assertEquals(before,prefs.getAll());assertEquals(0,provider.opens.get());
  }
 }
 @Test public void actual_descriptor_bytes_win_over_name_mime_size_and_are_never_stored()throws Exception {
  Map<String,?> before=prefs.getAll();try(ActivityController<ModelManagerActivity> c=open()){
   ModelManagerActivity a=c.get();int request=pick(a);a.onActivityResult(request,Activity.RESULT_OK,new Intent().setData(DOCUMENT));waitFor(a,"Inspection finished");
   TextView digest=a.getWindow().getDecorView().findViewWithTag("model-center-digest");assertEquals("3 bytes\nSHA256\nba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",digest.getText().toString());
   assertTrue(status(a).getText().toString().contains("Header unrecognized"));assertEquals(1,provider.opens.get());assertEquals(before,prefs.getAll());
   ExternalModelStore store=store();assertNull(store.selected(ExternalModelStore.Slot.AI));assertNull(store.selected(ExternalModelStore.Slot.STT));
   assertArrayEquals(new byte[]{'a','b','c'},Files.readAllBytes(file.toPath()));
  }
 }
 @Test public void empty_and_non_content_results_show_no_partial_hash_or_file_access()throws Exception {
  try(ActivityController<ModelManagerActivity> c=open()){
   ModelManagerActivity a=c.get();int request=pick(a);a.onActivityResult(request,Activity.RESULT_OK,new Intent().setData(Uri.fromFile(file)));assertTrue(status(a).getText().toString().contains("Could not read"));assertEquals(0,provider.opens.get());
   Files.write(file.toPath(),new byte[0]);request=pick(a);a.onActivityResult(request,Activity.RESULT_OK,new Intent().setData(DOCUMENT));waitFor(a,"file is empty");
   assertEquals(View.GONE,a.getWindow().getDecorView().findViewWithTag("model-center-digest").getVisibility());assertTrue(button(a,"model-center-close").isEnabled());
  }
 }
 @Test public void rotation_keeps_picker_but_process_recreation_never_replays_uri_or_old_result()throws Exception {
  Bundle saved=new Bundle();int oldRequest;
  try(ActivityController<ModelManagerActivity> c=open()){
   oldRequest=pick(c.get());c.recreate();assertNull(shadowOf(c.get()).getNextStartedActivity());c.saveInstanceState(saved);
  }
  saved.putString("document_uri",DOCUMENT.toString());
  try(ActivityController<ModelManagerActivity> c=Robolectric.buildActivity(ModelManagerActivity.class).create(saved).start().resume().visible()){
   ModelManagerActivity a=c.get();waitFor(a,"previous operation was interrupted");assertNull(shadowOf(a).getNextStartedActivity());assertEquals(0,provider.opens.get());
   a.onActivityResult(oldRequest,Activity.RESULT_OK,new Intent().setData(DOCUMENT));shadowOf(Looper.getMainLooper()).idle();assertEquals(0,provider.opens.get());
   int next=pick(a);assertEquals(oldRequest+1,next);a.onActivityResult(oldRequest,Activity.RESULT_OK,new Intent().setData(DOCUMENT));assertEquals(0,provider.opens.get());a.onActivityResult(next,Activity.RESULT_CANCELED,null);
  }
 }
 private ExternalModelStore store()throws Exception {return new ExternalModelStore(new File(app.getNoBackupFilesDir(),"models"),(a,f)->{});}
 private ExternalModelStore.Stored seed(ExternalModelStore store,ExternalModelStore.Slot slot)throws Exception {
  byte[] bytes="MODEL-UI-SYNTHETIC-FIXTURE".getBytes(java.nio.charset.StandardCharsets.US_ASCII);StringBuilder hash=new StringBuilder();for(byte b:MessageDigest.getInstance("SHA-256").digest(bytes))hash.append(String.format(java.util.Locale.ROOT,"%02x",b&255));
  ExternalModelStore.Spec spec=new ExternalModelStore.Spec(slot,"ui-fixture","MIT","https://example.invalid/ui-fixture","Synthetic storage fixture only",Collections.singletonList(new ExternalModelStore.Artifact("weights","ui-fixture",bytes.length,hash.toString())));
  return store.importModel(spec,store.selectedGeneration(slot),ExternalModelStore.LicenseReceipt.confirmed(spec),a->new ByteArrayInputStream(bytes),new ExternalModelStore.Transfer()).stored;
 }
 @Test public void deletion_cancel_and_stale_confirmation_preserve_current_generation_and_other_slot()throws Exception {
  ExternalModelStore store=store();ExternalModelStore.Stored first=seed(store,ExternalModelStore.Slot.AI),speech=seed(store,ExternalModelStore.Slot.STT);Map<String,?> before=prefs.getAll();
  try(ActivityController<ModelManagerActivity> c=open()){
   ModelManagerActivity a=c.get();assertTrue(button(a,"model-delete-AI").performClick());AlertDialog dialog=ShadowAlertDialog.getLatestAlertDialog();dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();assertEquals(first.generation,store.selected(ExternalModelStore.Slot.AI).generation);
   button(a,"model-delete-AI").performClick();dialog=ShadowAlertDialog.getLatestAlertDialog();ExternalModelStore.Stored changed=seed(store,ExternalModelStore.Slot.AI);
   dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();waitFor(a,"selection changed");assertEquals(changed.generation,store.selected(ExternalModelStore.Slot.AI).generation);assertEquals(speech.generation,store.selected(ExternalModelStore.Slot.STT).generation);assertEquals(before,prefs.getAll());
   button(a,"model-delete-AI").performClick();ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();waitFor(a,"files were deleted");assertNull(store.selected(ExternalModelStore.Slot.AI));assertEquals(speech.generation,store.selected(ExternalModelStore.Slot.STT).generation);assertEquals(before,prefs.getAll());
  }
 }
 @Test public void destroyed_confirmation_cannot_replay_delete_after_rotation()throws Exception {
  ExternalModelStore store=store();ExternalModelStore.Stored saved=seed(store,ExternalModelStore.Slot.AI);
  try(ActivityController<ModelManagerActivity> c=open()){
   button(c.get(),"model-delete-AI").performClick();Button old=ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE);c.recreate();old.performClick();shadowOf(Looper.getMainLooper()).idle();assertEquals(saved.generation,store.selected(ExternalModelStore.Slot.AI).generation);
  }
 }
 @Test public void corrupt_pointer_is_reported_as_corrupt_without_guessing_a_delete_identity()throws Exception {
  store().selected(ExternalModelStore.Slot.AI);File pointer=new File(app.getNoBackupFilesDir(),"models/ai/current");byte[] original="../unrelated\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII);Files.write(pointer.toPath(),original);
  try(ActivityController<ModelManagerActivity> c=open()){
   TextView state=c.get().getWindow().getDecorView().findViewWithTag("model-slot-state-AI");assertEquals("Stored files could not be verified",state.getText().toString());assertNull(button(c.get(),"model-delete-AI"));assertArrayEquals(original,Files.readAllBytes(pointer.toPath()));
  }
 }
 @Test @Config(qualifiers="w320dp-h497dp-mdpi") public void bilingual_light_dark_amoled_states_use_scroll_and_keep_full_disclosures()throws Exception {
  float oldScale=app.getResources().getConfiguration().fontScale;RuntimeEnvironment.setFontScale(1.3f);
  try{for(boolean english:new boolean[]{false,true})for(int palette:new int[]{0,1,2}){
   prefs.edit().putString("language",english?"en":"he").putBoolean("dark",palette>0).putBoolean("amoled",palette==2).commit();
   try(ActivityController<ModelManagerActivity> c=Robolectric.buildActivity(ModelManagerActivity.class).setup().visible()){
    ModelManagerActivity a=c.get();waitFor(a,english?"You can inspect":"ניתן לבדוק");View root=a.getWindow().getDecorView().findViewWithTag("model-center-root");assertEquals(english?View.LAYOUT_DIRECTION_LTR:View.LAYOUT_DIRECTION_RTL,root.getLayoutDirection());
    TextView disclosure=a.getWindow().getDecorView().findViewWithTag("model-center-disclosure");assertTrue(disclosure.getText().toString().contains(english?"dialer works without":"החייגן פועל בלעדיהם"));
    assertTrue(((TextView)a.getWindow().getDecorView().findViewWithTag("model-center-privacy")).getText().toString().contains(english?"No model is stored or activated":"לא נשמר ולא מופעל מודל"));
    assertEquals(52,button(a,"model-center-inspect").getMinHeight());assertTrue(root.getParent() instanceof android.widget.ScrollView);
    assertEquals(palette==0?View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR:0,a.getWindow().getDecorView().getSystemUiVisibility());
   }
  }}finally{RuntimeEnvironment.setFontScale(oldScale);}
 }
}
