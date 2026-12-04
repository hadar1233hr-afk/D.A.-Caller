package com.dacaller.app;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Insets;
import android.graphics.Paint;
import android.view.WindowInsets;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.test.InstrumentationTestCase;
import android.telecom.CallAudioState;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Real Android 13 render/interaction checks using synthetic data, never live calls. */
public final class CallLayoutSnapshotTest extends InstrumentationTestCase {
 private static final String PUBLIC_DIR="/sdcard/Download/DA-CALLER-snapshots";
 private static final String[] PANELS={"normal","audio","more","keypad"};
 private SharedPreferences settings;
 private Map<String,?> originalSettings;
 private String originalFontScale;

 @Override protected void setUp() throws Exception {
  super.setUp();
  Context target=getInstrumentation().getTargetContext();
  settings=target.getSharedPreferences("da_caller",Context.MODE_PRIVATE);
  originalSettings=settings.getAll();
  originalFontScale=shell("settings get system font_scale").trim();
  shell("mkdir -p "+PUBLIC_DIR);
 }

 @Override protected void tearDown() throws Exception {
  try{
   String scale=originalFontScale!=null&&originalFontScale.matches("[0-9]+(?:\\.[0-9]+)?")
     ?originalFontScale:"1.0";
   shell("settings put system font_scale "+scale);
   SharedPreferences.Editor restore=settings.edit().clear();
   for(Map.Entry<String,?> entry:originalSettings.entrySet()){
    Object value=entry.getValue();String key=entry.getKey();
    if(value instanceof String)restore.putString(key,(String)value);
    else if(value instanceof Boolean)restore.putBoolean(key,(Boolean)value);
    else if(value instanceof Integer)restore.putInt(key,(Integer)value);
    else if(value instanceof Long)restore.putLong(key,(Long)value);
    else if(value instanceof Float)restore.putFloat(key,(Float)value);
    else if(value instanceof Set)restore.putStringSet(key,new HashSet<>((Set<String>)value));
   }
   restore.commit();
  }finally{super.tearDown();}
 }

 public void testFiveDesignsBothThemesFourPanelsAndLargeFonts() throws Exception {
  StringBuilder failures=new StringBuilder();
  for(boolean largeFont:new boolean[]{false,true}){
   shell("settings put system font_scale "+(largeFont?"1.3":"1.0"));
   Thread.sleep(350);
   for(String style:CallThemes.IDS){
    for(boolean dark:new boolean[]{false,true}){
     configure(style,dark,"he");
     for(String panel:PANELS){
      Activity activity=launch(panel,true);
      String name="call-"+style+"-"+(dark?"dark":"light")+"-"+panel+"-"+
          (largeFont?"largefont":"standard");
      try{
       snapshot(activity,name);
       assertEquals("Font scale did not apply",largeFont?1.3f:1.0f,
          activity.getResources().getConfiguration().fontScale,0.05f);
       assertEquals("Hebrew root must use RTL",View.LAYOUT_DIRECTION_RTL,
          tagged(activity,"call-root").getLayoutDirection());
       assertCoreControlsVisible(activity,panel);
      }catch(AssertionError failure){
       failures.append(name).append(": ").append(failure.getMessage()).append('\n');
      }finally{finish(activity);}
     }
    }
   }
  }
  assertEquals("Visual bounds failures (all captures retained)","",failures.toString());
 }

 public void testSequentialPanelsCloseAndNeverOverlap() throws Exception {
  shell("settings put system font_scale 1.0");
  for(String style:CallThemes.IDS){
   configure(style,true,"he");
   Activity activity=launch("normal",false);
   try{
    assertPanels(activity,"normal");
    for(String panel:new String[]{"more","audio","keypad","more","keypad","audio"}){
     click(tagged(activity,"call-action-"+panel));
     assertPanels(activity,panel);
     assertCoreControlsVisible(activity,panel);
    }
    click(tagged(activity,"call-sheet-close"));
    assertPanels(activity,"normal");
    // The explicit close remains local; system Back now returns to the app.
    click(tagged(activity,"call-action-keypad"));
    click(tagged(activity,"call-sheet-close"));
    assertFalse(activity.isFinishing());
    assertPanels(activity,"normal");
   }finally{finish(activity);}
  }
 }

 public void testNoBluetoothRouteWithoutConnectedDeviceAndEnglishLayout() throws Exception {
  configure("pixel",false,"en");
  Activity activity=launch("audio",false);
  try{
   assertEquals(View.LAYOUT_DIRECTION_LTR,tagged(activity,"call-root").getLayoutDirection());
   assertFalse("Synthetic Bluetooth must be opt-in",hasText(activity.getWindow().getDecorView(),"Demo headset"));
   assertFalse("Synthetic connected headset must be opt-in",hasText(activity.getWindow().getDecorView(),"F901"));
   assertFalse("Disconnected Bluetooth must not be offered",hasText(activity.getWindow().getDecorView(),"Bluetooth"));
   assertCoreControlsVisible(activity,"audio");
   snapshot(activity,"call-pixel-light-audio-english-no-bluetooth");
  }finally{finish(activity);}
 }


 public void testAudioSelectionAndMuteRemainSynchronizedInEveryDesign() throws Exception {
  shell("settings put system font_scale 1.0");
  for(String style:CallThemes.IDS){
   configure(style,true,"he");
   Activity activity=launch("audio",false);
   try{
    click(tagged(activity,"audio-route-"+CallAudioState.ROUTE_SPEAKER));
    assertPanels(activity,"normal");
    assertTrue("Selected speaker not reflected in dock",tagged(activity,"call-action-audio").isSelected());
    click(tagged(activity,"call-action-mute"));
    assertTrue("Mute UI did not turn on",tagged(activity,"call-action-mute").isSelected());
    click(tagged(activity,"call-action-mute"));
    assertFalse("Mute UI did not turn off",tagged(activity,"call-action-mute").isSelected());
    click(tagged(activity,"call-action-audio"));
    assertTrue("Speaker sheet lost active route",tagged(activity,"audio-route-"+CallAudioState.ROUTE_SPEAKER).isSelected());
    click(tagged(activity,"audio-route-"+CallAudioState.ROUTE_EARPIECE));
    assertPanels(activity,"normal");
    assertFalse("Earpiece selection did not reset speaker highlight",tagged(activity,"call-action-audio").isSelected());
    assertCoreControlsVisible(activity,"normal");
   }finally{finish(activity);}
  }
 }

 public void testLongCallerNamesInBothLanguagesAtLargeFont() throws Exception {
  shell("settings put system font_scale 1.3");
  Thread.sleep(350);
  StringBuilder failures=new StringBuilder();
  for(String style:CallThemes.IDS){
   for(String language:new String[]{"he","en"}){
    configure(style,true,language);
    String caller=language.equals("he")?"דנה לדוגמה — שם ארוך לבדיקת תצוגה":
       "Dana Example — Long display name for testing";
    for(String panel:new String[]{"normal","audio"}){
     String name="call-"+style+"-dark-"+panel+"-longname-"+language;
     Activity activity=launch(panel,true,caller);
     try{
      snapshot(activity,name);
      assertEquals(language.equals("he")?View.LAYOUT_DIRECTION_RTL:View.LAYOUT_DIRECTION_LTR,
         tagged(activity,"call-root").getLayoutDirection());
      assertEquals("Caller text model lost the full display name",caller,
         ((TextView)tagged(activity,"call-caller")).getText().toString());
      assertCoreControlsVisible(activity,panel);
     }catch(AssertionError failure){
      failures.append(name).append(": ").append(failure.getMessage()).append('\n');
     }finally{finish(activity);}
    }
   }
  }
  assertEquals("Long caller layout failures (all captures retained)","",failures.toString());
 }

 private void configure(String theme,boolean dark,String language){
  assertTrue(settings.edit().putString("call_theme",theme).putString("language",language)
     .putBoolean("dark",dark).putBoolean("amoled",false)
     .putBoolean("animations",true).putBoolean("call_btn_keypad",true)
     .putBoolean("call_btn_mute",true).putBoolean("call_btn_speaker",true).commit());
 }

 private Activity launch(String panel,boolean bluetooth) throws Exception {
  return launch(panel,bluetooth,null);
 }

 private Activity launch(String panel,boolean bluetooth,String callerName) throws Exception {
  Context target=getInstrumentation().getTargetContext();
  Intent intent=new Intent(target,CallScreenActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
     .putExtra("preview_ui",true).putExtra("preview_panel",panel)
     .putExtra("preview_bluetooth",bluetooth);
  if(callerName!=null)intent.putExtra("preview_name",callerName);
  Activity activity=getInstrumentation().startActivitySync(intent);
  settle();
  assertFalse("Preview unexpectedly finished",activity.isFinishing());
  return activity;
 }

 private void settle() throws Exception {
  getInstrumentation().waitForIdleSync();
  Thread.sleep(400);
  getInstrumentation().waitForIdleSync();
 }

 private void finish(Activity activity) throws Exception {
  getInstrumentation().runOnMainSync(activity::finish);
  getInstrumentation().waitForIdleSync();
 }

 private void click(View view) throws Exception {
  assertFullyVisible(view);
  getInstrumentation().runOnMainSync(()->assertTrue("Control ignored click: "+view.getTag(),view.performClick()));
  settle();
 }

 private View tagged(Activity activity,String tag){
  View view=activity.getWindow().getDecorView().findViewWithTag(tag);
  assertNotNull("Missing control "+tag,view);return view;
 }

 private void assertCoreControlsVisible(Activity activity,String panel){
  assertFalse("Redundant app branding remains on call screen",hasText(tagged(activity,"call-root"),"DA CALLER"));
  assertFalse("Redundant Nothing app branding remains",hasText(tagged(activity,"call-root"),"DA / 01"));
  View end=tagged(activity,"call-end");assertFullyVisible(end);
  assertNotNull("Hangup must have a TalkBack label",end.getContentDescription());
  float density=activity.getResources().getDisplayMetrics().density;
  assertTrue("Hangup touch height too small",end.getHeight()>=47*density);
  for(String action:new String[]{"more","audio","mute","keypad"}){
   View control=tagged(activity,"call-action-"+action);
   assertFullyVisible(control);assertTextTreeFits(control,true);
  }
  assertPanels(activity,panel);
  if("normal".equals(panel))assertTextTreeFits(tagged(activity,"call-dock"),true);
  if(!"normal".equals(panel)){
   assertFullyVisible(tagged(activity,"call-sheet-close"));
   assertTextTreeFits(tagged(activity,"call-sheet-"+panel),false);
  }
  if("keypad".equals(panel))for(char digit:"123456789*0#".toCharArray()){
   View key=tagged(activity,"dtmf-"+digit);
   assertFullyVisible(key);assertTextTreeFits(key,true);
   TextView number=(TextView)tagged(activity,"dtmf-digit-"+digit);
   assertTrue("Call digit is too small",number.getTextSize()/activity.getResources().getDisplayMetrics().scaledDensity>=21.9f);
   if("pixel".equals(settings.getString("call_theme",""))){
    assertEquals("Google call digits lost their requested weight","'wght' 650",number.getFontVariationSettings());
    Paint expected=new Paint(number.getPaint());expected.setTypeface(activity.getResources().getFont(R.font.nunito_round));expected.setFontVariationSettings("'wght' 650");
    assertEquals("Google call digits lost the bundled round font's glyph widths",expected.measureText("0123456789*#"),number.getPaint().measureText("0123456789*#"),0.01f);
    assertEquals("Google call digits lost the bundled round font's glyph height",expected.getFontMetrics().ascent,number.getPaint().getFontMetrics().ascent,0.01f);
   }
  }
  assertHeroTextOutsideSheet(activity,panel);
  if("normal".equals(panel)&&"ivory".equals(settings.getString("call_theme",""))){
   Rect root=new Rect();assertTrue(tagged(activity,"call-root").getGlobalVisibleRect(root));
   for(String tag:new String[]{"call-caller","call-identity","call-portrait","call-phase","call-timer"}){
    View view=tagged(activity,tag);assertFullyVisible(view);Rect rect=new Rect();assertTrue(view.getGlobalVisibleRect(rect));
    assertEquals("Nothing caller stack is not centered: "+tag,root.exactCenterX(),rect.exactCenterX(),2f);
   }
  }
 }

 private void assertTextTreeFits(View view,boolean requireFullyVisible){
  if(!view.isShown()||view.getAlpha()==0)return;
  if(view instanceof TextView){
   TextView text=(TextView)view;
   if(text.length()==0)return;
   if(requireFullyVisible)assertFullyVisible(text);
   assertNotNull("Text has no glyph layout: "+text.getText(),text.getLayout());
   int last=text.getLayout().getLineCount()-1;
   int innerHeight=text.getHeight()-text.getCompoundPaddingTop()-text.getCompoundPaddingBottom();
   assertTrue("Text glyph rows clipped: "+text.getTag()+" '"+text.getText()+"' "+
      text.getLayout().getLineBottom(last)+"/"+innerHeight,
      text.getLayout().getLineBottom(last)<=innerHeight+1);
  }
  if(view instanceof ViewGroup){
   ViewGroup group=(ViewGroup)view;
   for(int i=0;i<group.getChildCount();i++)assertTextTreeFits(group.getChildAt(i),requireFullyVisible);
  }
 }

 private void assertHeroTextOutsideSheet(Activity activity,String panel){
  View barrier=tagged(activity,"normal".equals(panel)?"call-dock":"call-sheet-"+panel);
  Rect barrierBounds=new Rect();assertTrue(barrier.getGlobalVisibleRect(barrierBounds));
  boolean hasVisibleIdentity=false;
  for(String tag:new String[]{"call-caller","call-identity","call-timer"}){
   TextView text=(TextView)tagged(activity,tag);
   // A compact keypad may deliberately hide the caller; partial occlusion is a bug.
   if(!text.isShown()||text.getAlpha()==0||text.length()==0)continue;
   hasVisibleIdentity=true;
   assertTextTreeFits(text,true);
   Rect bounds=new Rect();assertTrue(text.getGlobalVisibleRect(bounds));
   assertFalse("Sheet slices visible hero text: "+tag+" "+bounds+" / "+barrierBounds,
      Rect.intersects(bounds,barrierBounds));
  }
  assertTrue("Call has no visible caller or timer",hasVisibleIdentity);
 }

 private void assertPanels(Activity activity,String expected){
  int shown=0;
  for(String panel:new String[]{"audio","more","keypad"}){
   View sheet=activity.getWindow().getDecorView().findViewWithTag("call-sheet-"+panel);
   boolean visible=sheet!=null&&sheet.isShown();
   assertEquals("Sheet state mismatch: "+panel,expected.equals(panel),visible);
   if(visible)shown++;
  }
  assertEquals("Overlapping sheets",expected.equals("normal")?0:1,shown);
 }

 private void assertFullyVisible(View view){
  assertTrue("Hidden control "+view.getTag(),view.isShown());
  Rect visible=new Rect();
  assertTrue("Offscreen control "+view.getTag(),view.getGlobalVisibleRect(visible));
  assertTrue("Clipped width "+view.getTag()+": "+visible.width()+"/"+view.getWidth(),
     visible.width()>=view.getWidth()-2);
  assertTrue("Clipped height "+view.getTag()+": "+visible.height()+"/"+view.getHeight(),
     visible.height()>=view.getHeight()-2);
 }

 private boolean hasText(View view,String needle){
  if(view instanceof android.widget.TextView&&
     ((android.widget.TextView)view).getText().toString().contains(needle))return true;
  if(view instanceof ViewGroup){
   ViewGroup group=(ViewGroup)view;
   for(int i=0;i<group.getChildCount();i++)if(hasText(group.getChildAt(i),needle))return true;
  }
  return false;
 }

 private void snapshot(Activity activity,String name) throws Exception {
  // Window ownership/appearance propagates asynchronously to SystemUI. Await
  // actual rendered contrast, then export precisely the compositor frame that
  // was checked. A separately timed shell screencap is not equivalent evidence.
  boolean dark=settings.getBoolean("dark",false)||settings.getBoolean("amoled",false);
  long deadline=SystemClock.uptimeMillis()+5000;int stable=0,samples=0;int[] pixels=new int[4];Bitmap screenshot=null;WindowInsets window=null;
  org.json.JSONArray observations=new org.json.JSONArray();
  try{
   do{
    WindowInsets before=activity.getWindow().getDecorView().getRootWindowInsets();boolean focused=activity.hasWindowFocus();
    if(screenshot!=null)screenshot.recycle();screenshot=getInstrumentation().getUiAutomation().takeScreenshot();
    window=activity.getWindow().getDecorView().getRootWindowInsets();
    boolean same=before!=null&&window!=null&&before.getInsets(WindowInsets.Type.systemBars()).equals(window.getInsets(WindowInsets.Type.systemBars()));
    pixels=new int[4];
    if(window!=null&&screenshot!=null)pixels=barPixels(screenshot,window,dark);
    boolean good=screenshot!=null&&SystemClock.uptimeMillis()<=deadline&&same&&focused&&activity.hasWindowFocus()&&window.isVisible(WindowInsets.Type.statusBars())&&window.isVisible(WindowInsets.Type.navigationBars())
     &&window.getInsets(WindowInsets.Type.navigationBars()).bottom>=Math.round(48*activity.getResources().getDisplayMetrics().density);
    for(int count:pixels)good&=count>=40;
    stable=good?stable+1:0;samples++;
    android.view.WindowInsetsController controller=activity.getWindow().getInsetsController();
    observations.put(new org.json.JSONObject().put("sample",samples).put("stable",stable)
     .put("focused_before",focused).put("focused_after",activity.hasWindowFocus())
     .put("attached",activity.getWindow().getDecorView().isAttachedToWindow())
     .put("legacy_appearance",activity.getWindow().getDecorView().getSystemUiVisibility())
     .put("controller_appearance",controller==null?-1:controller.getSystemBarsAppearance())
     .put("status_top_px",window==null?-1:window.getInsets(WindowInsets.Type.statusBars()).top)
     .put("navigation_bottom_px",window==null?-1:window.getInsets(WindowInsets.Type.navigationBars()).bottom)
     .put("status_pixels",pixels[0]).put("navigation_button_pixels",new org.json.JSONArray().put(pixels[1]).put(pixels[2]).put(pixels[3])));
    if(stable>=3)break;
    long remaining=deadline-SystemClock.uptimeMillis();if(remaining<=0)break;Thread.sleep(Math.min(100,remaining));
   }while(SystemClock.uptimeMillis()<deadline&&samples<50);
  assertNotNull("Screenshot unavailable",screenshot);
  File dir=new File(activity.getExternalFilesDir(null),"snapshots");assertTrue(dir.isDirectory()||dir.mkdirs());File frame=new File(dir,name+".png");
  try(FileOutputStream out=new FileOutputStream(frame)){assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG,100,out));}
  shell("cp "+frame.getAbsolutePath()+" "+PUBLIC_DIR+"/"+name+".png");
  assertNotNull("Window insets unavailable",window);
  Insets navigation=window.getInsets(WindowInsets.Type.navigationBars());
  Insets status=window.getInsets(WindowInsets.Type.statusBars());
  int density=activity.getResources().getDisplayMetrics().densityDpi;
  File insetsFile=new File(activity.getExternalFilesDir(null),"window-insets.json");
  String diagnostics="{\"api\":"+android.os.Build.VERSION.SDK_INT+",\"density_dpi\":"+density+
     ",\"status_bar_top_px\":"+status.top+",\"navigation_bar_bottom_px\":"+navigation.bottom+
     ",\"navigation_bar_visible\":"+window.isVisible(WindowInsets.Type.navigationBars())+"}";
  try(FileOutputStream out=new FileOutputStream(insetsFile)){
   out.write(diagnostics.getBytes(StandardCharsets.UTF_8));
  }
  shell("cp "+insetsFile.getAbsolutePath()+" "+PUBLIC_DIR+"/window-insets.json");
  org.json.JSONObject bars=new org.json.JSONObject().put("filename",name+".png").put("dark",dark).put("capture_method","UiAutomation.takeScreenshot")
   .put("required_pixels",40).put("required_stable_samples",3).put("consecutive_valid_samples",stable).put("sample_count",samples)
   .put("status_top_px",status.top).put("navigation_bottom_px",navigation.bottom).put("status_pixels",pixels[0])
   .put("navigation_button_pixels",new org.json.JSONArray().put(pixels[1]).put(pixels[2]).put(pixels[3])).put("observations",observations);
  File barFile=new File(dir,"call-bars-"+name+".json");try(FileOutputStream out=new FileOutputStream(barFile)){out.write(bars.toString(2).getBytes(StandardCharsets.UTF_8));}
  shell("cp "+barFile.getAbsolutePath()+" "+PUBLIC_DIR+"/"+barFile.getName());
   assertTrue("Actual native status and all three navigation glyphs must have stable contrast: "+name+" "+bars,stable>=3);
   assertEquals("CI density",240,density);
   assertTrue("Native Android navigation bar is hidden",window.isVisible(WindowInsets.Type.navigationBars()));
   assertTrue("Three-button navigation inset missing: "+diagnostics,
      navigation.bottom>=Math.round(40*activity.getResources().getDisplayMetrics().density));
   assertEquals("CI viewport width",480,screenshot.getWidth());
   assertEquals("CI viewport height",854,screenshot.getHeight());
   Set<Integer> colors=new HashSet<>();
   for(int y=80;y<screenshot.getHeight()-60;y+=9)
    for(int x=12;x<screenshot.getWidth()-12;x+=9)colors.add(screenshot.getPixel(x,y));
   assertTrue("Blank rendering: "+name,colors.size()>12);
  }finally{if(screenshot!=null)screenshot.recycle();}
 }
 private int[] barPixels(Bitmap image,WindowInsets window,boolean dark){
  int[] counts=new int[4];int top=window.getInsets(WindowInsets.Type.statusBars()).top,bottom=window.getInsets(WindowInsets.Type.navigationBars()).bottom;
  if(image.getWidth()!=480||image.getHeight()!=854||top!=36||bottom!=72)return counts;
  for(int y=0;y<top;y++)for(int x=0;x<image.getWidth()/2;x++)if(contrasts(image.getPixel(x,y),dark))counts[0]++;
  // Pinned API33 480x854/240dpi three-button SystemUI: glyph centers at the
  // quarter/half/three-quarter positions, within the actual navigation inset.
  int centerY=image.getHeight()-bottom/2;
  for(int button=1;button<=3;button++){int centerX=image.getWidth()*button/4;
   for(int y=centerY-18;y<centerY+18;y++)for(int x=centerX-18;x<centerX+18;x++)if(contrasts(image.getPixel(x,y),dark))counts[button]++;
  }return counts;
 }
 private boolean contrasts(int color,boolean dark){int sum=Color.red(color)+Color.green(color)+Color.blue(color);return dark?sum>600:sum<384;}

 private String shell(String command) throws Exception {
  ParcelFileDescriptor result=getInstrumentation().getUiAutomation().executeShellCommand(command);
  try(ParcelFileDescriptor.AutoCloseInputStream input=new ParcelFileDescriptor.AutoCloseInputStream(result);
      ByteArrayOutputStream output=new ByteArrayOutputStream()){
   byte[] buffer=new byte[4096];int count;
   while((count=input.read(buffer))!=-1)output.write(buffer,0,count);
   return new String(output.toByteArray(),StandardCharsets.UTF_8);
  }
 }
}
