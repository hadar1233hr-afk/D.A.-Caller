package com.dacaller.app;

import android.Manifest;
import android.annotation.TargetApi;
import android.app.Activity;
import android.content.ContentProviderOperation;
import android.content.ContentProviderResult;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.Build;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.test.InstrumentationTestRunner;
import android.util.AtomicFile;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.ArrayList;
import org.json.JSONArray;
import org.json.JSONObject;

/** Explicit test-only runner, never discovered as one of the normal 44 TestCases.
 * Uses only owned fixtures on an API33 emulator signed with the permanent pin.
 */
@TargetApi(33)
public final class UpgradeFixtureInstrumentation extends InstrumentationTestRunner {
 private static final String CERT="c48c08f768c34eb9f6a07934d9cdab2a973b1c44a829497e5169f5dd87efd4fe";
 private static final String NUMBER="0500099977",MARKER="da-caller-upgrade-fixture.json";
 private static final String[] KEYS={"language","dark","amoled","call_theme","archive_extra","island_background_opacity"};
 private Bundle arguments;
 private boolean fixtureMode;
 private boolean modelCenterMode;
 private Context target;
 private String stage="guard";
 @Override public void onCreate(Bundle values){
  modelCenterMode=values!=null&&values.containsKey("model_center_phase");
  if(modelCenterMode){arguments=values;start();return;}
  fixtureMode=values!=null&&values.containsKey("fixture_phase");
  if(!fixtureMode){super.onCreate(values);return;}
  arguments=values;start();
 }
 @Override public void onStart(){
  if(modelCenterMode){runModelCenter();return;}
  if(!fixtureMode){super.onStart();return;}
  Bundle result=new Bundle();
  try{
   target=getTargetContext();String nonce=arguments.getString("fixture_nonce"),phase=arguments.getString("fixture_phase");
   require(nonce!=null&&nonce.matches("[a-f0-9]{32}"),"Invalid fixture nonce");
   require(Build.VERSION.SDK_INT==33&&("ranchu".equals(Build.HARDWARE)||"goldfish".equals(Build.HARDWARE)),"Disposable API33 emulator required");
   JSONObject installed=installed();int code=installed.getInt("version_code");String name=installed.getString("version_name");
   require((code==24&&name.equals("0.15.0"))||(code==25&&name.equals("0.15.0-upgrade.test.1")),"Unexpected installed fixture version");
   require(!SettingsBackup.hasPendingRestore(target),"Pending backup recovery must not be touched");
   JSONObject proof=new JSONObject().put("phase",phase).put("nonce",nonce).put("installed",installed)
    .put("emulator_only",true).put("fixture_scope","Owned disposable-emulator test data only; no owner data");
   if("seed".equals(phase)){
    require(code==24,"Seed only the exact 0.15 baseline");stage="seed";seed(nonce);proof.put("state",state(nonce));
   }else if("verify".equals(phase)){
    require(code==25,"Verify only the higher-code test candidate");stage="verify";proof.put("state",state(nonce));
   }else if("cleanup".equals(phase))cleanup(nonce,proof);
   else throw new AssertionError("Unknown fixture phase");
   require(!SettingsBackup.hasPendingRestore(target),"Fixture must not start or alter backup recovery");
   proof.put("passed",true);result.putString("da_upgrade_json",proof.toString());finish(Activity.RESULT_OK,result);
  }catch(Throwable failure){
   // No provider data, file contents or exception text enter instrumentation logs.
   result.putString("da_upgrade_error",failure.getClass().getSimpleName());result.putString("da_upgrade_error_stage",stage);finish(Activity.RESULT_CANCELED,result);
  }
 }
 private void runModelCenter(){
  Bundle result=new Bundle();
  try{
   target=getTargetContext();String nonce=arguments.getString("model_center_nonce");
   require(!arguments.containsKey("fixture_phase")&&"inspect".equals(arguments.getString("model_center_phase")),"Explicit model-center phase only");
   require(nonce!=null&&nonce.matches("[a-f0-9]{32}"),"Invalid model-center nonce");
   require(Build.VERSION.SDK_INT==33&&("ranchu".equals(Build.HARDWARE)||"goldfish".equals(Build.HARDWARE)),"Disposable API33 emulator required");
   JSONObject identity=installed();require(identity.getInt("version_code")==24&&"0.15.0".equals(identity.getString("version_name")),"Exact model-center baseline required");
   require(!SettingsBackup.hasPendingRestore(target),"Pending backup recovery must not be touched");
   JSONObject proof=ModelCenterNativeProbe.execute(this,nonce).put("installed",identity);
   result.putString("da_model_center_json",proof.toString());finish(Activity.RESULT_OK,result);
  }catch(Throwable failure){result.putString("da_model_center_error",failure.getClass().getSimpleName());result.putString("da_model_center_stage",ModelCenterNativeProbe.stage);finish(Activity.RESULT_CANCELED,result);}
 }
 private static void require(boolean value,String message){if(!value)throw new AssertionError(message);}
 private static String sha(byte[] bytes)throws Exception{StringBuilder hex=new StringBuilder();for(byte b:MessageDigest.getInstance("SHA-256").digest(bytes))hex.append(String.format(java.util.Locale.ROOT,"%02x",b&255));return hex.toString();}
 private JSONObject installed()throws Exception{
  PackageInfo p=target.getPackageManager().getPackageInfo("com.dacaller.app",PackageManager.GET_SIGNING_CERTIFICATES);
  require("com.dacaller.app".equals(target.getPackageName()),"Wrong target package");
  require(p.signingInfo!=null&&!p.signingInfo.hasMultipleSigners()&&p.signingInfo.getApkContentsSigners().length==1,"Exactly one installed signer required");
  String cert=sha(p.signingInfo.getApkContentsSigners()[0].toByteArray());require(CERT.equals(cert),"Permanent installed signer required");
  require(p.applicationInfo.uid>=10000&&p.applicationInfo.uid<100000,"User0 application UID required");
  return new JSONObject().put("package",target.getPackageName()).put("version_name",p.versionName).put("version_code",p.getLongVersionCode())
   .put("certificate_sha256",cert).put("uid",p.applicationInfo.uid);
 }
 private File marker(){return new File(target.getFilesDir(),MARKER);}
 private File sentinel(String nonce){return new File(target.getFilesDir(),"da-caller-upgrade-"+nonce+".bin");}
 private String contactName(String nonce){return "DA Caller Upgrade Fixture "+nonce;}
 private SharedPreferences prefs(){return target.getSharedPreferences("da_caller",Context.MODE_PRIVATE);}
 private JSONObject originals()throws Exception{
  JSONObject result=new JSONObject();java.util.Map<String,?> all=prefs().getAll();
  for(String key:KEYS){Object value=all.get(key);require(value==null||value instanceof String||value instanceof Boolean||value instanceof Integer,"Unexpected preference type");
   result.put(key,new JSONObject().put("present",all.containsKey(key)).put("value",value==null?JSONObject.NULL:value));}
  return result;
 }
 private void writeMarker(JSONObject value)throws Exception{
  AtomicFile file=new AtomicFile(marker());FileOutputStream out=file.startWrite();
  try{out.write(value.toString().getBytes(StandardCharsets.UTF_8));file.finishWrite(out);}catch(Throwable failure){file.failWrite(out);throw failure;}
 }
 private JSONObject readMarker(String nonce)throws Exception{
  require(marker().isFile()&&marker().length()<=1_000_000,"Fixture marker missing or oversized");
  JSONObject value=new JSONObject(new String(new AtomicFile(marker()).readFully(),StandardCharsets.UTF_8));
  require(nonce.equals(value.getString("nonce")),"Fixture marker belongs to another run");
  String prefix=(Long.parseLong(nonce.substring(0,10),16)+1)+"|";
  require(value.getString("archive_key").matches(java.util.regex.Pattern.quote(prefix)+"[1-9][0-9]*\\|1\\|"+NUMBER),"Archive ownership key differs from nonce");
  require(value.getString("other_archive_sha256").matches("[a-f0-9]{64}"),"Original archive hash missing");
  JSONObject original=value.getJSONObject("original_preferences");require(original.length()==KEYS.length,"Original preference scope differs");
  for(String key:KEYS){JSONObject p=original.getJSONObject(key);require(p.length()==2&&p.get("present") instanceof Boolean,"Original preference presence/type invalid");
   Object v=p.get("value");require(p.getBoolean("present")?(v instanceof String||v instanceof Boolean||v instanceof Integer):v==JSONObject.NULL,"Original preference value invalid");}
  return value;
 }
 private JSONObject row(CallArchive.BackupRow r)throws Exception{
  return new JSONObject().put("key",r.key).put("call_id",r.callId).put("number",r.number).put("at_ms",r.atMs).put("seconds",r.seconds)
   .put("kind",r.kind).put("last_seen_ms",r.lastSeenMs).put("missing_since_ms",r.missingSinceMs).put("seen_generation",r.seenGeneration);
 }
 private JSONArray otherArchive(String ownKey)throws Exception{
  JSONArray rows=new JSONArray();for(CallArchive.BackupRow r:CallArchive.captureBackup(target).rows)if(!r.key.equals(ownKey))rows.put(row(r));return rows;
 }
 private void seed(String nonce)throws Exception{
  require(!marker().exists()&&!new File(marker()+".bak").exists()&&!new File(marker()+".new").exists()&&!sentinel(nonce).exists(),"Never overwrite existing fixture/private data");
  require(target.checkSelfPermission(Manifest.permission.READ_CONTACTS)==PackageManager.PERMISSION_GRANTED,"Baseline contact read must be granted");
  long stamp=System.currentTimeMillis(),id=Long.parseLong(nonce.substring(0,10),16)+1;
  String key=id+"|"+stamp+"|1|"+NUMBER;
  JSONObject metadata=new JSONObject().put("nonce",nonce).put("original_preferences",originals()).put("archive_key",key)
   .put("other_archive_sha256",sha(otherArchive(key).toString().getBytes(StandardCharsets.UTF_8)));
  require(findContact(nonce)==-1,"Owned contact identity already exists");
  for(CallArchive.BackupRow r:CallArchive.captureBackup(target).rows)require(!r.key.equals(key),"Owned archive key already exists");
  writeMarker(metadata); // Durable ownership before any fixture mutation.
  require(prefs().edit().putString("language","he").putBoolean("dark",true).putBoolean("amoled",true).putString("call_theme","ivory")
   .putString("archive_extra",CallArchive.OFF).putInt("island_background_opacity",37).commit(),"Fixture preferences must reach disk");
  try(FileOutputStream out=new FileOutputStream(sentinel(nonce))){out.write(("DA_CALLER_UPGRADE_FIXTURE:"+nonce+"\n").getBytes(StandardCharsets.UTF_8));out.getFD().sync();}
  ContentValues values=new ContentValues();values.put("key",key);values.put("call_id",id);values.put("number",NUMBER);values.put("at_ms",stamp);
  values.put("seconds",31);values.put("kind",1);values.put("last_seen_ms",stamp);values.put("missing_since_ms",stamp);values.put("seen_generation",7);
  try(CallArchive helper=new CallArchive(target)){require(helper.getWritableDatabase().insertOrThrow("saved",null,values)!=-1,"Owned archive insert failed");}
  ArrayList<ContentProviderOperation> ops=new ArrayList<>();
  ops.add(ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI).withValue(ContactsContract.RawContacts.ACCOUNT_TYPE,null).withValue(ContactsContract.RawContacts.ACCOUNT_NAME,null).build());
  ops.add(ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI).withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID,0)
   .withValue(ContactsContract.Data.MIMETYPE,ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE).withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME,contactName(nonce)).build());
  ops.add(ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI).withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID,0)
   .withValue(ContactsContract.Data.MIMETYPE,ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE).withValue(ContactsContract.CommonDataKinds.Phone.NUMBER,NUMBER).build());
  getUiAutomation().adoptShellPermissionIdentity(Manifest.permission.WRITE_CONTACTS);
  try{ContentProviderResult[] created=target.getContentResolver().applyBatch(ContactsContract.AUTHORITY,ops);metadata.put("raw_contact_id",Long.parseLong(created[0].uri.getLastPathSegment()))
   .put("name_data_id",Long.parseLong(created[1].uri.getLastPathSegment())).put("phone_data_id",Long.parseLong(created[2].uri.getLastPathSegment()));writeMarker(metadata);}
  finally{getUiAutomation().dropShellPermissionIdentity();}
 }
 private long findContact(String nonce)throws Exception{
  // Aggregate DISPLAY_NAME may belong to another contact after aggregation.
  // The exact nonce belongs to our own StructuredName Data row instead.
  long found=-1;try(Cursor c=target.getContentResolver().query(ContactsContract.Data.CONTENT_URI,
   new String[]{ContactsContract.Data.RAW_CONTACT_ID},ContactsContract.Data.MIMETYPE+"=? AND "+ContactsContract.Data.DATA1+"=?",
   new String[]{ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE,contactName(nonce)},null)){
   require(c!=null,"Owned contact query unavailable");while(c.moveToNext()){require(found==-1,"Ambiguous owned contact identity");found=c.getLong(0);}}
  return found;
 }
 private JSONObject state(String nonce)throws Exception{
  JSONObject metadata=readMarker(nonce);long raw=findContact(nonce);require(raw>0&&raw==metadata.getLong("raw_contact_id"),"Exact raw contact identity must survive");
  JSONArray data=new JSONArray();try(Cursor c=target.getContentResolver().query(ContactsContract.Data.CONTENT_URI,new String[]{ContactsContract.Data._ID,ContactsContract.Data.MIMETYPE,ContactsContract.Data.DATA1},
   ContactsContract.Data.RAW_CONTACT_ID+"=?",new String[]{Long.toString(raw)},ContactsContract.Data._ID+" ASC")){
   require(c!=null,"Owned contact Data rows unavailable");while(c.moveToNext())data.put(new JSONArray().put(c.getLong(0)).put(c.getString(1)).put(c.isNull(2)?JSONObject.NULL:c.getString(2)));}
  boolean nameFound=false,phoneFound=false;for(int i=0;i<data.length();i++){JSONArray r=data.getJSONArray(i);
   if(r.getLong(0)==metadata.getLong("name_data_id")&&ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE.equals(r.getString(1))&&contactName(nonce).equals(r.getString(2)))nameFound=true;
   if(r.getLong(0)==metadata.getLong("phone_data_id")&&ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE.equals(r.getString(1))&&NUMBER.equals(r.getString(2)))phoneFound=true;}
  require(nameFound&&phoneFound,"Exact owned name/phone Data IDs and values must survive");
  JSONObject selected=new JSONObject();for(String k:KEYS)selected.put(k,prefs().getAll().get(k));
  require("he".equals(selected.getString("language"))&&selected.getBoolean("dark")&&selected.getBoolean("amoled")&&"ivory".equals(selected.getString("call_theme"))
   &&CallArchive.OFF.equals(selected.getString("archive_extra"))&&selected.getInt("island_background_opacity")==37,"Seeded preferences changed");
  JSONObject archived=null;for(CallArchive.BackupRow r:CallArchive.captureBackup(target).rows)if(r.key.equals(metadata.getString("archive_key"))){require(archived==null,"Duplicate owned archive row");archived=row(r);}
  require(archived!=null,"Owned archive row missing");String other=sha(otherArchive(metadata.getString("archive_key")).toString().getBytes(StandardCharsets.UTF_8));
  require(other.equals(metadata.getString("other_archive_sha256")),"Unrelated archive rows changed");
  byte[] bytes=Files.readAllBytes(sentinel(nonce).toPath());require(new String(bytes,StandardCharsets.UTF_8).equals("DA_CALLER_UPGRADE_FIXTURE:"+nonce+"\n"),"Private fixture bytes changed");
  return new JSONObject().put("raw_contact_id",raw).put("contact_data",data).put("preferences",selected).put("archive",archived)
   .put("other_archive_sha256",other).put("private_data_sha256",sha(bytes)).put("ownership_journal_sha256",sha(new AtomicFile(marker()).readFully())).put("nonce",nonce);
 }
 private void contactGone(long raw)throws Exception{
  try(Cursor c=target.getContentResolver().query(ContactsContract.RawContacts.CONTENT_URI,new String[]{ContactsContract.RawContacts._ID},ContactsContract.RawContacts._ID+"=?",new String[]{Long.toString(raw)},null)){require(c!=null&&!c.moveToFirst(),"Owned raw contact row remains");}
  try(Cursor c=target.getContentResolver().query(ContactsContract.Data.CONTENT_URI,new String[]{ContactsContract.Data._ID},ContactsContract.Data.RAW_CONTACT_ID+"=?",new String[]{Long.toString(raw)},null)){require(c!=null&&!c.moveToFirst(),"Owned contact Data rows remain");}
 }
 private void cleanup(String nonce,JSONObject proof)throws Exception{
  stage="cleanup_journal";
  // Missing app data can leave provider rows behind. Never call that cleanup.
  require(marker().exists(),"Missing ownership journal; cleanup cannot be verified");
  String expected=arguments.getString("fixture_journal_sha256");
  if(expected!=null)require(expected.matches("[a-f0-9]{64}")&&expected.equals(sha(new AtomicFile(marker()).readFully())),"Original ownership journal changed; do not trust restoration values");
  JSONObject metadata=readMarker(nonce);
  ArrayList<Throwable> failures=new ArrayList<>();
  // Cleanup must still remove our own rows if a faulty update lost read access.
  // This does not grant runtime flags or make the prior verify phase pass.
  try{stage="cleanup_contact";getUiAutomation().adoptShellPermissionIdentity(Manifest.permission.READ_CONTACTS,Manifest.permission.WRITE_CONTACTS);
   try{long raw=findContact(nonce);
    if(raw>0){if(metadata.has("raw_contact_id"))require(raw==metadata.getLong("raw_contact_id"),"Cleanup must retain exact owned contact ID");
     require(target.getContentResolver().delete(ContactsContract.RawContacts.CONTENT_URI.buildUpon().appendQueryParameter(ContactsContract.CALLER_IS_SYNCADAPTER,"true").build(),ContactsContract.RawContacts._ID+"=? AND "+ContactsContract.RawContacts.ACCOUNT_TYPE+" IS NULL AND "+ContactsContract.RawContacts.ACCOUNT_NAME+" IS NULL",new String[]{Long.toString(raw)})==1,"Owned contact cleanup failed");contactGone(raw);
    }else if(metadata.has("raw_contact_id"))contactGone(metadata.getLong("raw_contact_id"));
    require(findContact(nonce)==-1,"Owned contact still present");
   }finally{getUiAutomation().dropShellPermissionIdentity();}
  }catch(Throwable failure){failures.add(failure);}
  try{stage="cleanup_archive";
   try(CallArchive helper=new CallArchive(target)){helper.getWritableDatabase().delete("saved","key=? AND number=?",new String[]{metadata.getString("archive_key"),NUMBER});}
   for(CallArchive.BackupRow r:CallArchive.captureBackup(target).rows)require(!r.key.equals(metadata.getString("archive_key")),"Owned archive row remains");
   require(metadata.getString("other_archive_sha256").equals(sha(otherArchive(metadata.getString("archive_key")).toString().getBytes(StandardCharsets.UTF_8))),"Cleanup must preserve all unrelated archive rows");
  }catch(Throwable failure){failures.add(failure);}
  try{stage="cleanup_preferences";JSONObject original=metadata.getJSONObject("original_preferences");SharedPreferences.Editor edit=prefs().edit();
   for(String key:KEYS){JSONObject p=original.getJSONObject(key);if(!p.getBoolean("present"))edit.remove(key);else{Object v=p.get("value");
    if(v instanceof String)edit.putString(key,(String)v);else if(v instanceof Boolean)edit.putBoolean(key,(Boolean)v);else if(v instanceof Integer)edit.putInt(key,(Integer)v);else throw new AssertionError("Unsupported original preference type");}}
   require(edit.commit(),"Original preference restoration must reach disk");require(original.toString().equals(originals().toString()),"Original preference values/types not restored");
  }catch(Throwable failure){failures.add(failure);}
  try{stage="cleanup_private_fixture";if(sentinel(nonce).exists())require(sentinel(nonce).delete(),"Owned private fixture cleanup failed");}catch(Throwable failure){failures.add(failure);}
  if(!failures.isEmpty()){stage="cleanup_incomplete";AssertionError failure=new AssertionError("Owned fixture cleanup incomplete; journal retained");for(Throwable error:failures)failure.addSuppressed(error);throw failure;}
  new AtomicFile(marker()).delete();require(!marker().exists()&&!new File(marker()+".bak").exists()&&!new File(marker()+".new").exists(),"Owned marker cleanup failed");
  proof.put("fixture_removed",true).put("original_preferences_restored",true).put("unrelated_archive_preserved",true);
 }
}
