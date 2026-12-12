package com.dacaller.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Bundle;
import android.os.Build;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.provider.Settings;
import android.view.View;
import android.view.inspector.WindowInspector;
import android.widget.Button;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONArray;
import org.json.JSONObject;

/** Explicit separate native phase, not an extra/default JUnit case. The real
 * picker launch is intercepted only to choose a tiny test-only local provider;
 * actual ContentResolver descriptors, bytes, Activity lifecycle and views run.
 * This is not real model import/inference or manual DocumentsUI coverage. */
final class ModelCenterNativeProbe {
 static String stage="guard";
 private final Instrumentation instrumentation;private final Context target;private final SharedPreferences prefs;
 private final String nonce;private final Uri document;private final File directory,publicDirectory;private final JSONObject frames=new JSONObject(),checks=new JSONObject(),palettes=new JSONObject();
 private ModelManagerActivity activity;private ExternalModelStore store;private String aiGeneration,sttGeneration;private File sentinel;
 private final ArrayList<ExternalModelStore.Stored> ownedFixtures=new ArrayList<>();
 private ModelCenterNativeProbe(Instrumentation instrumentation,String nonce)throws Exception {
  this.instrumentation=instrumentation;target=instrumentation.getTargetContext();prefs=target.getSharedPreferences("da_caller",Context.MODE_PRIVATE);this.nonce=nonce;
  document=Uri.parse("content://"+ModelInspectionDocumentProvider.AUTHORITY+"/"+nonce);
  require(nonce!=null&&nonce.matches("[a-f0-9]{32}"),"Fresh bounded fixture nonce required");
  File external=target.getExternalFilesDir(null);require(external!=null,"Owned external capture storage required");
  directory=new File(external,"model-center-snapshots/"+nonce);
  publicDirectory=new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),"DA-CALLER-model-center-snapshots/"+nonce);
 }
 static JSONObject execute(Instrumentation instrumentation,String nonce)throws Exception {return new ModelCenterNativeProbe(instrumentation,nonce).run();}
 private static void require(boolean condition,String message){if(!condition)throw new AssertionError(message);}
 private static String sha(byte[] bytes)throws Exception {StringBuilder out=new StringBuilder();for(byte b:MessageDigest.getInstance("SHA-256").digest(bytes))out.append(String.format(java.util.Locale.ROOT,"%02x",b&255));return out.toString();}
 private void ui(Runnable action){instrumentation.runOnMainSync(action);instrumentation.waitForIdleSync();}
 private <T>T main(java.util.concurrent.Callable<T> action)throws Exception {
  AtomicReference<T> value=new AtomicReference<>();AtomicReference<Throwable> error=new AtomicReference<>();
  ui(()->{try{value.set(action.call());}catch(Throwable e){error.set(e);}});if(error.get()!=null)throw new AssertionError("Native UI operation failed",error.get());return value.get();
 }
 private View view(String tag){View v=activity.getWindow().getDecorView().findViewWithTag(tag);require(v!=null,"Required tagged view missing");return v;}
 private String text(String tag)throws Exception{return main(()->((TextView)view(tag)).getText().toString());}
 private void await(String expected)throws Exception {
  for(int i=0;i<200;i++){if(text("model-center-status").contains(expected))return;Thread.sleep(25);}throw new AssertionError("Native state did not finish");
 }
 private void reveal(String tag)throws Exception {
  for(int attempt=0;attempt<80;attempt++){
   ui(()->{View v=view(tag);v.requestRectangleOnScreen(new Rect(0,0,v.getWidth(),v.getHeight()),true);});Thread.sleep(25);
   if(main(()->{View v=view(tag);Rect actual=new Rect();return v.getWidth()>0&&v.getHeight()>0&&v.isShown()&&v.getGlobalVisibleRect(actual)&&actual.width()==v.getWidth()&&actual.height()==v.getHeight();}))return;
  }
  throw new AssertionError("Required view must be fully visible after native layout settles");
 }
 private void click(String tag)throws Exception {reveal(tag);ui(()->{View v=view(tag);require(v.isEnabled()&&v.performClick(),"Required action unavailable");});}
 private void open(boolean english,int palette)throws Exception {
  close();prefs.edit().putString("language",english?"en":"he").putBoolean("dark",palette>0).putBoolean("amoled",palette==2).commit();
  activity=(ModelManagerActivity)instrumentation.startActivitySync(new Intent(target,ModelManagerActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
  instrumentation.waitForIdleSync();await(english?"You can inspect":"ניתן לבדוק");
  for(int i=0;i<100&&!main(()->activity.getWindow().getDecorView().hasWindowFocus());i++)Thread.sleep(20);
  require(main(()->activity.getWindow().getDecorView().hasWindowFocus()),"Actual model-center window focus required");
  require(Math.abs(activity.getResources().getConfiguration().fontScale-1.3f)<0.01,"Actual native font1.3 required");
  require(main(()->view("model-center-root").getLayoutDirection())==(english?View.LAYOUT_DIRECTION_LTR:View.LAYOUT_DIRECTION_RTL),"Actual RTL/LTR differs");
  if(palette==2)require(main(()->activity.getWindow().getNavigationBarColor())==android.graphics.Color.BLACK,"Actual AMOLED bar required");
 }
 private void close(){if(activity!=null){ModelManagerActivity old=activity;ui(old::finish);activity=null;}}
 private static String shellPath(File path){String value=path.getAbsolutePath();require(value.matches("[A-Za-z0-9_./-]+"),"Only fixed capture paths may reach the shell");return value;}
 private String shell(String command)throws Exception {
  try(ParcelFileDescriptor descriptor=instrumentation.getUiAutomation().executeShellCommand(command);
      ParcelFileDescriptor.AutoCloseInputStream input=new ParcelFileDescriptor.AutoCloseInputStream(descriptor);
      ByteArrayOutputStream output=new ByteArrayOutputStream()){
   byte[] buffer=new byte[256];int count;while((count=input.read(buffer))!=-1){require(output.size()+count<=4096,"Bounded capture export response required");output.write(buffer,0,count);}
   return output.toString("UTF-8").trim();
  }
 }
 private void capture(String name)throws Exception {
  instrumentation.waitForIdleSync();Thread.sleep(100);
  require(main(()->{for(View root:WindowInspector.getGlobalWindowViews())if(root.isShown()&&root.hasWindowFocus()&&root.getContext().getPackageName().equals(target.getPackageName()))return true;return false;}),"App-owned focused native window required");
  Bitmap bitmap=instrumentation.getUiAutomation().takeScreenshot();require(bitmap!=null&&bitmap.getWidth()==480&&bitmap.getHeight()==854,"Actual480x854 compositor capture required");
  File output=new File(directory,name);try(FileOutputStream stream=new FileOutputStream(output)){require(bitmap.compress(Bitmap.CompressFormat.PNG,100,stream),"Actual screenshot export failed");}finally{bitmap.recycle();}
  // App UID writes only its own external files. The existing test shell bridge
  // exports that exact frame to Downloads; no broad storage permission is used.
  String exported=shellPath(new File(publicDirectory,name)),hash=sha(Files.readAllBytes(output.toPath()));
  shell("cp "+shellPath(output)+" "+exported);
  String[] copied=shell("sha256sum "+exported).split("\\s+");
  require(copied.length==2&&copied[0].equals(hash)&&copied[1].equals(exported),"Actual exported frame bytes differ");
  frames.put(name,new JSONObject().put("sha256",hash).put("capture","UiAutomation.takeScreenshot").put("width",480).put("height",854));
 }
 private void provider(String method){Bundle result=target.getContentResolver().call(document,method,nonce,null);require(result!=null&&result.getBoolean("ok"),"Owned provider fixture failed");}
 private Intent inspect(Uri uri)throws Exception {
  AtomicReference<Intent> launched=new AtomicReference<>();
  Instrumentation.ActivityMonitor monitor=new Instrumentation.ActivityMonitor(){
   @Override public Instrumentation.ActivityResult onStartActivity(Intent intent){
    if(!Intent.ACTION_OPEN_DOCUMENT.equals(intent.getAction()))return null;launched.set(new Intent(intent));return new Instrumentation.ActivityResult(Activity.RESULT_OK,new Intent().setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
   }
  };
  instrumentation.addMonitor(monitor);try{click("model-center-inspect");for(int i=0;i<100&&launched.get()==null;i++)Thread.sleep(20);require(launched.get()!=null,"Actual SAF launch missing");}
  finally{instrumentation.removeMonitor(monitor);}
  Intent intent=launched.get();require(intent.hasCategory(Intent.CATEGORY_OPENABLE)&&intent.getBooleanExtra(Intent.EXTRA_LOCAL_ONLY,false)&&"*/*".equals(intent.getType()),"Actual local-only/openable SAF intent differs");
  require(intent.getFlags()==Intent.FLAG_GRANT_READ_URI_PERMISSION&&intent.getData()==null,"Read only, no persistent URI grant required");return intent;
 }
 private ExternalModelStore.Stored seed(ExternalModelStore.Slot slot)throws Exception {
  byte[] bytes=("MODEL-NATIVE-SYNTHETIC-FIXTURE:"+nonce+":"+slot.name()).getBytes(StandardCharsets.US_ASCII);
  ExternalModelStore.Spec spec=new ExternalModelStore.Spec(slot,"native-fixture-"+nonce,"MIT","https://example.invalid/native-fixture","Disposable emulator synthetic storage fixture; not model weights",
   Collections.singletonList(new ExternalModelStore.Artifact("fixture","native-fixture",bytes.length,sha(bytes))));
  ExternalModelStore.Result imported=store.importModel(spec,store.selectedGeneration(slot),ExternalModelStore.LicenseReceipt.confirmed(spec),a->new ByteArrayInputStream(bytes),new ExternalModelStore.Transfer());
  // Publication can succeed while removal of the previous generation fails.
  // Record ownership before rejecting that result, so finally can still clean
  // the new selection and cannot overlook an older owned generation.
  ExternalModelStore.Stored stored=imported.stored;ownedFixtures.add(stored);
  if(slot==ExternalModelStore.Slot.AI)aiGeneration=stored.generation;else sttGeneration=stored.generation;
  require(!imported.cleanupPending,"Fixture replacement left pending generation cleanup");
  return stored;
 }
 private Button dialogButton(int id)throws Exception {
  for(int attempt=0;attempt<100;attempt++){
   Button button=main(()->{for(View root:WindowInspector.getGlobalWindowViews()){
    if(!root.isAttachedToWindow()||!root.isShown()||!root.hasWindowFocus()||!root.getContext().getPackageName().equals(target.getPackageName()))continue;
    View v=root.findViewById(id);if(v instanceof Button&&v.isShown()&&v.isEnabled())return (Button)v;
   }return null;});
   if(button!=null)return button;Thread.sleep(25);
  }
  throw new AssertionError("Actual focused confirmation button missing");
 }
 private void awaitDialogDismissed()throws Exception {
  for(int attempt=0;attempt<100;attempt++){
   if(main(()->activity.getWindow().getDecorView().hasWindowFocus()))return;
   Thread.sleep(25);
  }
  throw new AssertionError("Actual activity focus did not return after confirmation");
 }
 private JSONObject run()throws Exception {
  int airplane=Settings.Global.getInt(target.getContentResolver(),"airplane_mode_on",-1),wifi=Settings.Global.getInt(target.getContentResolver(),"wifi_on",-1);
  require(airplane==1&&wifi==0,"Actual airplane mode and Wi-Fi off required");
  require(!directory.exists()&&directory.mkdirs(),"Fresh owned capture directory required");
  // UiAutomation runs argv directly, so do not rely on shell operators/quoting.
  String exported=shellPath(publicDirectory);require(shell("ls -d "+exported).isEmpty(),"Fresh shell export directory required");
  shell("mkdir -p "+exported);require(shell("ls -d "+exported).equals(exported),"Actual export directory creation required");
  store=new ExternalModelStore(new File(target.getNoBackupFilesDir(),"models"),(a,f)->{require(new String(Files.readAllBytes(f.toPath()),StandardCharsets.US_ASCII).startsWith("MODEL-NATIVE-SYNTHETIC-FIXTURE:"),"Only explicit tiny native fixture format accepted");});
  require(store.selectedGeneration(ExternalModelStore.Slot.AI)==null&&store.selectedGeneration(ExternalModelStore.Slot.STT)==null,"Refuse pre-existing model selections");
  Map<String,?> originals=new HashMap<>(prefs.getAll());
  for(String key:new String[]{"language","dark","amoled"})require(!originals.containsKey(key)||("language".equals(key)?originals.get(key) instanceof String:originals.get(key) instanceof Boolean),"Known original palette preference type required before mutation");
  JSONObject result=new JSONObject().put("phase","inspect").put("nonce",nonce).put("emulator_only",true).put("api",Build.VERSION.SDK_INT).put("hardware",Build.HARDWARE).put("airplane_mode_on",airplane).put("wifi_on",wifi)
   .put("picker_method","Actual ACTION_OPEN_DOCUMENT launch intercepted to return a test-only provider URI; no manual DocumentsUI or real model import claim");
  boolean providerCreated=false;Throwable failure=null;
  try{
   stage="palettes";
   for(boolean english:new boolean[]{true,false})for(int palette=0;palette<3;palette++){
    open(english,palette);String key=(palette==0?"light":palette==1?"dark":"amoled")+"-"+(english?"en":"he");
    palettes.put(key,new JSONObject().put("font_scale",activity.getResources().getConfiguration().fontScale).put("layout_direction",main(()->view("model-center-root").getLayoutDirection()))
     .put("navigation_color",String.format(java.util.Locale.ROOT,"%08x",main(()->activity.getWindow().getNavigationBarColor()))));
    for(String slot:Arrays.asList("AI","STT"))require(text("model-slot-state-"+slot).equals(english?"No stored model":"לא נשמר מודל"),"Actual missing-model state required");
    require(text("model-center-disclosure").contains(english?"dialer works without":"החייגן פועל בלעדיהם"),"Basic dialer independence disclosure missing");
    reveal("model-center-disclosure");capture("models-empty-"+key+"-top.png");reveal("model-center-privacy");capture("models-empty-"+key+"-bottom.png");checks.put("palette_"+key,true);
   }
   open(true,0);stage="bytes";providerCreated=true;provider("new_abc");inspect(document);await("Inspection finished");
   require(text("model-center-digest").equals("3 bytes\nSHA256\nba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"),"Actual descriptor digest/byte count differs");
   require(text("model-center-status").contains("Header unrecognized"),"Provider MIME/name must not establish model identity");reveal("model-center-digest");capture("models-inspected-bytes.png");checks.put("actual_descriptor_bytes_metadata_ignored",true);
   stage="prefix";provider("prefix");inspect(document);await("Inspection finished");require(text("model-center-status").contains("Only a GGUF header prefix")&&text("model-center-status").contains("unverified"),"Header prefix must not imply format or compatibility");
   reveal("model-center-status");capture("models-prefix-only.png");checks.put("prefix_is_not_model_validation",true);
   stage="empty";provider("empty");inspect(document);await("file is empty");require(main(()->view("model-center-digest").getVisibility())==View.GONE,"Failed inspection must not reveal a digest");reveal("model-center-status");capture("models-empty-file.png");checks.put("empty_file_no_partial_hash",true);
   stage="invalid_uri";inspect(Uri.parse("file:///not-a-model"));await("Could not read");require(store.selected(ExternalModelStore.Slot.AI)==null&&store.selected(ExternalModelStore.Slot.STT)==null,"Inspection must never import or activate model bytes");checks.put("non_content_rejected_no_models_stored",true);
   close();stage="deletion";sentinel=new File(target.getNoBackupFilesDir(),"model-center-sentinel-"+nonce+".bin");require(!sentinel.exists(),"Fresh owned sentinel required");Files.write(sentinel.toPath(),nonce.getBytes(StandardCharsets.US_ASCII));
   aiGeneration=seed(ExternalModelStore.Slot.AI).generation;sttGeneration=seed(ExternalModelStore.Slot.STT).generation;open(true,0);
   require(text("model-slot-state-AI").equals("Files stored; engine unavailable"),"Stored bytes must not imply inference readiness");click("model-delete-AI");capture("models-delete-confirmation.png");
   stage="deletion_cancel";Button negative=dialogButton(AlertDialog.BUTTON_NEGATIVE);ui(()->require(negative.performClick(),"Actual cancellation unavailable"));awaitDialogDismissed();require(store.selected(ExternalModelStore.Slot.AI).generation.equals(aiGeneration),"Cancelled deletion changed selection");checks.put("delete_cancel_preserves_selection",true);
   stage="deletion_stale_open";click("model-delete-AI");Button positive=dialogButton(AlertDialog.BUTTON_POSITIVE);stage="deletion_stale_replace";aiGeneration=seed(ExternalModelStore.Slot.AI).generation;stage="deletion_stale_confirm";Button stalePositive=positive;ui(()->require(stalePositive.performClick(),"Actual stale confirmation unavailable"));awaitDialogDismissed();await("selection changed");
   require(store.selected(ExternalModelStore.Slot.AI).generation.equals(aiGeneration),"Stale confirmation removed replacement");reveal("model-center-status");capture("models-delete-stale.png");checks.put("stale_confirmation_rejected",true);
   stage="deletion_fresh_confirm";click("model-delete-AI");Button freshPositive=dialogButton(AlertDialog.BUTTON_POSITIVE);ui(()->require(freshPositive.performClick(),"Actual fresh confirmation unavailable"));awaitDialogDismissed();await("files were deleted");
   require(store.selected(ExternalModelStore.Slot.AI)==null&&store.selected(ExternalModelStore.Slot.STT).generation.equals(sttGeneration)&&Arrays.equals(Files.readAllBytes(sentinel.toPath()),nonce.getBytes(StandardCharsets.US_ASCII)),"Deletion must preserve other slot and unrelated private bytes");
   reveal("model-center-status");capture("models-delete-finished.png");checks.put("scoped_delete_other_slot_and_private_sentinel_preserved",true);
  }catch(Throwable e){failure=e;throw e;}
  finally{
   if(failure==null)stage="cleanup";
   ArrayList<Throwable> cleanupErrors=new ArrayList<>();
   try{close();}catch(Throwable cleanup){cleanupErrors.add(cleanup);}
   for(ExternalModelStore.Slot slot:ExternalModelStore.Slot.values())try{
     String current=store.selectedGeneration(slot);if(current==null)continue;String owned=slot==ExternalModelStore.Slot.AI?aiGeneration:sttGeneration;
     require(current.equals(owned),"Never clean another selection");require(!store.delete(slot,owned).cleanupPending,"Owned fixture cleanup incomplete");
   }catch(Throwable cleanup){cleanupErrors.add(cleanup);}
   try{
    if(sentinel!=null&&sentinel.exists()){require(Arrays.equals(Files.readAllBytes(sentinel.toPath()),nonce.getBytes(StandardCharsets.US_ASCII)),"Never delete changed sentinel");Files.delete(sentinel.toPath());}
   }catch(Throwable cleanup){cleanupErrors.add(cleanup);}
   try{if(providerCreated)provider("remove");}catch(Throwable cleanup){cleanupErrors.add(cleanup);}
   try{
    SharedPreferences.Editor editor=prefs.edit();for(String key:new String[]{"language","dark","amoled"}){
     Object value=originals.get(key);if(!originals.containsKey(key))editor.remove(key);else if(value instanceof String)editor.putString(key,(String)value);else if(value instanceof Boolean)editor.putBoolean(key,(Boolean)value);else throw new AssertionError("Unknown original palette preference");
    }
    require(editor.commit()&&originals.equals(prefs.getAll()),"Exact original preferences required after cleanup");
   }catch(Throwable cleanup){cleanupErrors.add(cleanup);}
   try{
    require(store.selected(ExternalModelStore.Slot.AI)==null&&store.selected(ExternalModelStore.Slot.STT)==null,"Owned selections must be absent after cleanup");
    for(ExternalModelStore.Stored owned:ownedFixtures)for(File file:owned.files.values()){
     require(!Files.exists(file.getParentFile().toPath(),LinkOption.NOFOLLOW_LINKS),"Owned fixture generation directory remains after cleanup");
    }
   }catch(Throwable cleanup){cleanupErrors.add(cleanup);}
   if(!cleanupErrors.isEmpty()){
    if(failure!=null){for(Throwable cleanup:cleanupErrors)failure.addSuppressed(cleanup);}
    else{AssertionError cleanup=new AssertionError("Owned cleanup or exact preference restoration failed");for(Throwable error:cleanupErrors)cleanup.addSuppressed(error);throw cleanup;}
   }
  }
  require(ownedFixtures.size()==3,"All three published fixture generations must be tracked");
  result.put("fixture_cleanup_verified",true).put("original_preferences_restored",true)
   .put("owned_fixture_generations_removed",true).put("owned_fixture_generation_count",ownedFixtures.size());
  return result.put("checks",checks).put("palettes",palettes).put("frames",frames).put("passed",true).put("model_import_verified",false).put("inference_verified",false).put("manual_documents_ui_verified",false);
 }
}
