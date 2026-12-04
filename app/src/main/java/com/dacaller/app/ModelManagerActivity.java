package com.dacaller.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsetsController;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/** Optional external model status and read-only local file inspection.
 * No authenticated catalog/real validator/engine is available yet. Consequently
 * no import, download, inference or readiness action is exposed by this screen. */
public final class ModelManagerActivity extends Activity {
 private Session session;private TextView status,digest;private LinearLayout slots;
 private Button inspect,cancel,refresh;private ProgressBar progress;private AlertDialog confirmation;
 private boolean english,dark;private int background,ink,surface,dialogTheme;
 private int dp(float n){return Math.round(getResources().getDisplayMetrics().density*n);}
 private String tr(String he,String en){return english?en:he;}
 private LinearLayout column(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
 private GradientDrawable shape(int color){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(18));return d;}
 private TextView text(String value,int size,boolean bold){
  TextView v=new TextView(this);v.setText(value);v.setTextSize(size);v.setTextColor(ink);v.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
  v.setPadding(dp(8),dp(10),dp(8),dp(10));AppAppearance.font(v,bold);return v;
 }
 private Button button(String he,String en,String tag){
  Button v=new Button(this);v.setText(tr(he,en));v.setTag(tag);v.setAllCaps(false);v.setMinHeight(dp(52));v.setTextSize(15);
  v.setTextColor(NexPalette.primaryText(dark));v.setBackground(shape(NexPalette.soft(dark)));AppAppearance.font(v,true);
  v.setPadding(dp(12),dp(12),dp(12),dp(12));return v;
 }
 private void add(LinearLayout parent,View child){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(8);parent.addView(child,p);}
 @Override public void onCreate(Bundle state){
  super.onCreate(state);SharedPreferences prefs=getSharedPreferences("da_caller",MODE_PRIVATE);
  english=I18n.isEnglish(this);dark=prefs.getBoolean("dark",false)||prefs.getBoolean("amoled",false);
  background=NexPalette.background(dark,prefs.getBoolean("amoled",false));surface=NexPalette.surface(dark,prefs.getBoolean("amoled",false));ink=NexPalette.ink(dark);
  dialogTheme=dark?R.style.AppDialogDark:R.style.AppDialogLight;
  LinearLayout root=column();root.setTag("model-center-root");root.setLayoutDirection(english?View.LAYOUT_DIRECTION_LTR:View.LAYOUT_DIRECTION_RTL);
  root.setPadding(dp(16),dp(10),dp(16),dp(24));root.setBackgroundColor(background);
  ScrollView viewport=new ScrollView(this);viewport.setFillViewport(true);viewport.setBackgroundColor(background);viewport.addView(root,new ScrollView.LayoutParams(-1,-2));setContentView(viewport);
  TextView title=text(tr("מודלים מקומיים","Local models"),23,true);title.setTag("model-center-title");add(root,title);
  TextView note=text(tr("מודלי דיבור ועוזר הם אופציונליים. החייגן פועל בלעדיהם. אין כרגע מודל מאומת ומנוע פעיל; ייבוא והורדה עדיין אינם זמינים.",
    "Speech and assistant models are optional. The dialer works without them. No verified model and active engine are available yet; import and download are unavailable."),15,false);note.setTag("model-center-disclosure");add(root,note);
  slots=column();slots.setTag("model-center-slots");add(root,slots);
  status=text("",15,false);status.setTag("model-center-status");status.setBackground(shape(surface));add(root,status);
  digest=text("",13,false);digest.setTag("model-center-digest");digest.setTextDirection(View.TEXT_DIRECTION_LTR);digest.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);digest.setTextIsSelectable(true);add(root,digest);
  progress=new ProgressBar(this);progress.setTag("model-center-progress");progress.setContentDescription(tr("בודק קובץ מקומי","Inspecting local file"));add(root,progress);
  inspect=button("בדיקת קובץ מקומי בלבד","Inspect local file only","model-center-inspect");inspect.setOnClickListener(v->choose());add(root,inspect);
  cancel=button("בטל בדיקה","Cancel inspection","model-center-cancel");cancel.setOnClickListener(v->session.cancelInspection());add(root,cancel);
  refresh=button("רענן מצב אחסון","Refresh stored status","model-center-refresh");refresh.setOnClickListener(v->session.load());add(root,refresh);
  Button close=button("סגור","Close","model-center-close");close.setOnClickListener(v->{session.dispose();finish();});add(root,close);
  TextView privacy=text(tr("הבדיקה קוראת רק את הקובץ שתבחר ומציגה מספר בתים ו־SHA256. זיהוי כותרת אינו אימות פורמט, רישיון או תאימות. לא נשמר ולא מופעל מודל. בחר קובץ מקומי כדי לעבוד ללא רשת; אין שליחת נתונים.",
    "Inspection reads only your selected file and shows bytes read and SHA256. A detected header does not validate format, license or compatibility. No model is stored or activated. Choose an on-device file to work offline; no data is uploaded."),14,false);privacy.setTag("model-center-privacy");add(root,privacy);
  Object retained=getLastNonConfigurationInstance();
  if(retained instanceof Session)session=(Session)retained;
  else session=new Session(getApplicationContext(),state==null?17000:state.getInt("next_picker",17000),state!=null);
  session.observer=this;render();if(retained==null)session.load();applySystemBars();
 }
 private void applySystemBars(){
  if(session==null)return;getWindow().setStatusBarColor(background);getWindow().setNavigationBarColor(background);
  getWindow().getDecorView().setSystemUiVisibility(dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
  if(Build.VERSION.SDK_INT>=30){WindowInsetsController c=getWindow().getInsetsController();if(c!=null){int mask=WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;c.setSystemBarsAppearance(dark?0:mask,mask);}}
 }
 @Override protected void onResume(){super.onResume();applySystemBars();}
 @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(focus)applySystemBars();}
 private void choose(){
  int request=session.pick();if(request<0)return;
  Intent document=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
  document.putExtra(Intent.EXTRA_LOCAL_ONLY,true);document.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
  try{startActivityForResult(document,request);}catch(RuntimeException failure){session.pickerFailed();}
 }
 @Override protected void onActivityResult(int request,int result,Intent data){
  super.onActivityResult(request,result,data);if(!session.accepts(request))return;
  session.pickerRequest=-1;
  if(result!=RESULT_OK||data==null||data.getData()==null){session.phase=Phase.CANCELLED;session.changed();return;}
  Uri uri=data.getData();if(!"content".equals(uri.getScheme())||uri.getAuthority()==null||uri.getAuthority().isEmpty()){session.phase=Phase.READ_ERROR;session.changed();return;}
  session.inspect(uri);
 }
 private void confirm(SlotInfo row){
  if(session.busy()||row.generation==null)return;
  final String displayedGeneration=row.generation;final ExternalModelStore.Slot slot=row.slot;
  confirmation=new AlertDialog.Builder(this,dialogTheme).setTitle(tr("מחיקת מודל מקומי?","Delete stored model?"))
   .setMessage(tr("יימחקו רק הקבצים של הבחירה המוצגת. אנשי קשר, שיחות, הגדרות והמודל השני יישמרו. אם הבחירה תשתנה, המחיקה תידחה.",
     "Only this displayed selection's files will be deleted. Contacts, calls, settings and the other model are preserved. A changed selection rejects this confirmation."))
   .setNegativeButton(tr("ביטול","Cancel"),(d,w)->{})
   .setPositiveButton(tr("מחק מודל","Delete model"),(d,w)->{if(!isFinishing()&&!isDestroyed()&&confirmation!=null&&confirmation.isShowing())session.remove(slot,displayedGeneration);}).create();AppAppearance.show(confirmation);
 }
 private void render(){
  if(session==null||isFinishing()||isDestroyed())return;boolean busy=session.busy();slots.removeAllViews();
  for(SlotInfo row:session.rows){
   LinearLayout card=column();card.setBackground(shape(surface));card.setPadding(dp(8),dp(4),dp(8),dp(8));card.setTag("model-slot-"+row.slot.name());
   add(card,text(row.slot==ExternalModelStore.Slot.AI?tr("מודל עוזר","Assistant model"):tr("מודל דיבור","Speech model"),18,true));
   String label=row.state==StoredState.ABSENT?tr("לא נשמר מודל","No stored model"):
    row.state==StoredState.STORED?tr("קבצים שמורים; מנוע אינו זמין","Files stored; engine unavailable"):
    row.state==StoredState.CORRUPT?tr("לא ניתן לאמת את הקבצים השמורים","Stored files could not be verified"):
    tr("מצב האחסון אינו זמין כעת","Stored status is unavailable right now");
   TextView state=text(label,15,false);state.setTag("model-slot-state-"+row.slot.name());add(card,state);
   if(row.id!=null)add(card,text(row.id,14,false));
   if(row.generation!=null){Button delete=button("מחיקת המודל השמור","Delete stored model","model-delete-"+row.slot.name());delete.setEnabled(!busy);delete.setOnClickListener(v->confirm(row));add(card,delete);}
   add(slots,card);
  }
  progress.setVisibility(busy&&session.phase!=Phase.PICKING?View.VISIBLE:View.GONE);inspect.setEnabled(!busy);refresh.setEnabled(!busy);
  cancel.setVisibility(session.active!=null?View.VISIBLE:View.GONE);cancel.setEnabled(session.phase==Phase.INSPECTING);
  String message;
  switch(session.phase){
   case LOADING:message=tr("קורא את מצב האחסון המקומי…","Reading local stored status…");break;
   case PICKING:message=tr("בחר קובץ מקומי דרך Android.","Choose an on-device file using Android.");break;
   case INSPECTING:message=tr("בודק את הבתים של הקובץ. לא מייבא מודל…","Inspecting the file bytes. No model is being imported…");break;
   case CANCELLING:message=tr("מבטל; ממתין לסיום הקריאה ולסגירת ספק הקובץ…","Cancelling; waiting for the read and file provider to finish…");break;
   case CANCELLED:message=tr("הבדיקה בוטלה. לא נשמר מודל.","Inspection cancelled. No model was stored.");break;
   case EMPTY:message=tr("הקובץ ריק. לא נשמר מודל.","The file is empty. No model was stored.");break;
   case LARGE:message=tr("הקובץ חורג ממגבלת הבדיקה של 2 GiB. לא נשמר מודל.","The file exceeds the 2 GiB inspection limit. No model was stored.");break;
   case READ_ERROR:message=tr("לא ניתן לקרוא את הקובץ. בחר קובץ מקומי נגיש; לא נשמר מודל.","Could not read the file. Choose an accessible on-device file; no model was stored.");break;
   case BUSY:message=tr("בדיקה קודמת עדיין מסתיימת. אפשר לסגור ולנסות בהמשך.","An earlier inspection is still finishing. You can close and try later.");break;
   case DELETING:message=tr("מוחק את הבחירה שאושרה. סגירת המסך אינה מבטלת מחיקה שכבר החלה…","Deleting the confirmed selection. Closing this screen does not cancel deletion already started…");break;
   case INSPECTED:message=tr("הבדיקה הסתיימה. לא נשמר ולא הופעל מודל. ","Inspection finished. No model was stored or activated. ")+
    (session.result.ggufPrefix?tr("זוהה רצף כותרת GGUF בלבד; הפורמט והתאימות לא אומתו.","Only a GGUF header prefix was detected; format and compatibility are unverified."):
      tr("הכותרת לא זוהתה; אין אימות פורמט או תאימות.","Header unrecognized; format and compatibility are unverified."));break;
   default:message=session.interrupted?tr("פעולה קודמת הופסקה. לא נפתחה מחדש גישה לקובץ.","A previous operation was interrupted. File access was not reopened."):
     tr("ניתן לבדוק קובץ מקומי בלי לשמור או להפעיל אותו.","You can inspect a local file without storing or activating it.");
  }
  if(session.notice!=null)message+="\n"+notice(session.notice);status.setText(message);
  digest.setVisibility(session.phase==Phase.INSPECTED?View.VISIBLE:View.GONE);
  digest.setText(session.phase==Phase.INSPECTED?session.result.bytes+" bytes\nSHA256\n"+session.result.sha256:"");
 }
 private String notice(Notice value){
  if(value==Notice.DELETED)return tr("בחירת המודל וקבציה נמחקו.","The model selection and its files were deleted.");
  if(value==Notice.CLEANUP)return tr("הבחירה נוקתה, אך חלק מהקבצים עדיין דורשים ניקוי.","The selection was cleared, but some files still need cleanup.");
  if(value==Notice.STALE)return tr("הבחירה השתנתה; המחיקה נדחתה. אשר מחדש את הבחירה הנוכחית.","The selection changed; deletion was rejected. Review the current selection before confirming again.");
  return tr("לא ניתן להשלים את המחיקה. בדוק את המצב הנוכחי.","Could not complete deletion. Check the current stored status.");
 }
 @Override protected void onStop(){super.onStop();if(session!=null&&!isChangingConfigurations())session.cancelInspection();}
 @Override public Object onRetainNonConfigurationInstance(){return session;}
 @Override protected void onSaveInstanceState(Bundle state){super.onSaveInstanceState(state);state.putInt("next_picker",session.nextPicker);}
 @Override protected void onDestroy(){if(confirmation!=null)confirmation.dismiss();if(session!=null){if(session.observer==this)session.observer=null;if(!isChangingConfigurations())session.dispose();}super.onDestroy();}

 private enum Phase {READY,LOADING,PICKING,INSPECTING,CANCELLING,CANCELLED,INSPECTED,EMPTY,LARGE,READ_ERROR,BUSY,DELETING}
 private enum StoredState {ABSENT,STORED,CORRUPT,UNAVAILABLE}
 private enum Notice {DELETED,CLEANUP,STALE,ERROR}
 private static final class SlotInfo {
  final ExternalModelStore.Slot slot;final StoredState state;final String generation,id;
  SlotInfo(ExternalModelStore.Slot slot,StoredState state,String generation,String id){this.slot=slot;this.state=state;this.generation=generation;this.id=id;}
 }
 private static final class Inspection {
  final long epoch;final CancellationSignal signal=new CancellationSignal();final ModelFileInspector.Cancellation cancellation=new ModelFileInspector.Cancellation();
  Inspection(long epoch){this.epoch=epoch;}
 }
 /** Retains application-context work only. No URI, consent or deletion is saved
  * for automatic replay after process death. One process-wide provider read can
  * be active; an uncooperative provider cannot queue unbounded new readers. */
 private static final class Session {
  private static final ExecutorService STORE=Executors.newSingleThreadExecutor(),READ=Executors.newSingleThreadExecutor(),CANCEL=Executors.newFixedThreadPool(2);
  private static final AtomicBoolean READER_BUSY=new AtomicBoolean();
  final Context app;final Handler main=new Handler(Looper.getMainLooper());final boolean interrupted;
  ModelManagerActivity observer;Phase phase=Phase.READY;Notice notice;long epoch;int nextPicker,pickerRequest=-1;boolean disposed;
  List<SlotInfo> rows=Collections.emptyList();ModelFileInspector.Result result;Inspection active;
  Session(Context app,int nextPicker,boolean interrupted){this.app=app;this.nextPicker=nextPicker;this.interrupted=interrupted;}
  boolean busy(){return phase==Phase.LOADING||phase==Phase.PICKING||phase==Phase.INSPECTING||phase==Phase.CANCELLING||phase==Phase.DELETING;}
  void changed(){if(observer!=null)observer.render();}
  ExternalModelStore store()throws IOException{return new ExternalModelStore(new File(app.getNoBackupFilesDir(),"models"),(artifact,file)->{throw new IOException("No reviewed model format is available");});}
  List<SlotInfo> readSlots(){
   List<SlotInfo> values=new ArrayList<>();
   for(ExternalModelStore.Slot slot:ExternalModelStore.Slot.values()){
    try{ExternalModelStore store=store();ExternalModelStore.Stored stored=store.selected(slot);
     values.add(stored==null?new SlotInfo(slot,StoredState.ABSENT,null,null):new SlotInfo(slot,StoredState.STORED,stored.generation,stored.spec.id));
    }catch(IOException|RuntimeException failure){
     boolean corrupt=failure instanceof ExternalModelStore.Failure&&((ExternalModelStore.Failure)failure).code==ExternalModelStore.Code.CORRUPT;
     String generation=null;if(corrupt)
      try{generation=store().selectedGeneration(slot);}catch(IOException|RuntimeException ignored){}
     values.add(new SlotInfo(slot,corrupt?StoredState.CORRUPT:StoredState.UNAVAILABLE,generation,null));
    }
   }
   return Collections.unmodifiableList(values);
  }
  void load(){if(disposed||busy())return;long ticket=++epoch;phase=Phase.LOADING;result=null;changed();STORE.execute(()->{List<SlotInfo> read=readSlots();main.post(()->{if(disposed||ticket!=epoch)return;rows=read;phase=Phase.READY;changed();});});}
  int pick(){if(disposed||busy())return -1;if(nextPicker<17000||nextPicker>65535){phase=Phase.READ_ERROR;changed();return -1;}result=null;notice=null;phase=Phase.PICKING;pickerRequest=nextPicker++;changed();return pickerRequest;}
  boolean accepts(int request){return !disposed&&phase==Phase.PICKING&&pickerRequest==request;}
  void pickerFailed(){pickerRequest=-1;phase=Phase.READ_ERROR;changed();}
  void inspect(Uri uri){
   if(disposed)return;
   if(!READER_BUSY.compareAndSet(false,true)){phase=Phase.BUSY;changed();return;}
   Inspection operation=new Inspection(++epoch);active=operation;phase=Phase.INSPECTING;result=null;changed();
   READ.execute(()->{
    ModelFileInspector.Result inspected=null;Phase outcome=Phase.READ_ERROR;
    try{
     inspected=ModelFileInspector.inspect(()->{
      ParcelFileDescriptor file=app.getContentResolver().openFileDescriptor(uri,"r",operation.signal);
      if(file==null)throw new IOException("File provider returned no descriptor");
      return new ParcelFileDescriptor.AutoCloseInputStream(file);
     },operation.cancellation);outcome=Phase.INSPECTED;
    }catch(ModelFileInspector.Failure failure){outcome=failure.code==ModelFileInspector.Code.CANCELLED?Phase.CANCELLED:failure.code==ModelFileInspector.Code.EMPTY?Phase.EMPTY:failure.code==ModelFileInspector.Code.TOO_LARGE?Phase.LARGE:Phase.READ_ERROR;}
    catch(IOException|RuntimeException failure){outcome=operation.cancellation.requested()?Phase.CANCELLED:Phase.READ_ERROR;}
    finally{READER_BUSY.set(false);}
    final ModelFileInspector.Result completed=inspected;final Phase completedPhase=outcome;
    main.post(()->{if(disposed||active!=operation||epoch!=operation.epoch)return;active=null;phase=operation.cancellation.requested()?Phase.CANCELLED:completedPhase;result=phase==Phase.INSPECTED?completed:null;changed();});
   });
  }
  void cancelInspection(){
   Inspection operation=active;if(operation==null||operation.cancellation.requested())return;
   operation.cancellation.request();if(!disposed){phase=Phase.CANCELLING;changed();}
   CANCEL.execute(operation.cancellation::closeInput);CANCEL.execute(()->{try{operation.signal.cancel();}catch(RuntimeException ignored){}});
  }
  void remove(ExternalModelStore.Slot slot,String displayedGeneration){
   if(disposed||busy())return;long ticket=++epoch;phase=Phase.DELETING;result=null;notice=null;changed();
   STORE.execute(()->{Notice outcome;try{outcome=store().delete(slot,displayedGeneration).cleanupPending?Notice.CLEANUP:Notice.DELETED;}
    catch(ExternalModelStore.Failure failure){outcome=failure.code==ExternalModelStore.Code.STALE?Notice.STALE:Notice.ERROR;}catch(IOException|RuntimeException failure){outcome=Notice.ERROR;}
    List<SlotInfo> read=readSlots();final Notice completed=outcome;main.post(()->{if(disposed||ticket!=epoch)return;rows=read;notice=completed;phase=Phase.READY;changed();});});
  }
  void dispose(){if(disposed)return;disposed=true;++epoch;pickerRequest=-1;cancelInspection();observer=null;result=null;}
 }
}
