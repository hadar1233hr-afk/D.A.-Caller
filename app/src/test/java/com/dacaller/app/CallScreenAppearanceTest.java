package com.dacaller.app;

import static org.junit.Assert.*;

import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Rect;
import android.graphics.Paint;
import android.graphics.Point;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.util.ReflectionHelpers;
import static org.robolectric.util.ReflectionHelpers.ClassParameter.from;
import java.lang.reflect.Array;
import java.util.List;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.LooperMode;

/** Native font metrics on the smallest supported call viewport; no Telecom fixture claims. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33,application=Application.class,qualifiers="w320dp-h570dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class CallScreenAppearanceTest {
 private ActivityController<CallScreenActivity> controller;
 private SharedPreferences prefs;
 private float originalFontScale;
 private ViewGroup root;
 private static final String[] PANELS={"normal","audio","keypad","more"};

 @Before public void prepare(){
  Application app=RuntimeEnvironment.getApplication();
  prefs=app.getSharedPreferences("da_caller",Context.MODE_PRIVATE);prefs.edit().clear().commit();
  originalFontScale=app.getResources().getConfiguration().fontScale;
  RuntimeEnvironment.setFontScale(1.3f);PhoneSessionService.current=null;PhoneSessionService.instance=null;
 }
 @After public void clean(){close();RuntimeEnvironment.setFontScale(originalFontScale);PhoneSessionService.current=null;PhoneSessionService.instance=null;}
 private void close(){if(controller!=null){controller.pause().stop().destroy();controller=null;}}
 private CallScreenActivity open(String style,String panel,String language,String name){
  close();prefs.edit().putString("call_theme",style).putString("language",language).commit();
  Intent preview=new Intent(RuntimeEnvironment.getApplication(),CallScreenActivity.class)
    .putExtra("preview_ui",true).putExtra("preview_panel",panel).putExtra("preview_name",name);
  controller=Robolectric.buildActivity(CallScreenActivity.class,preview).setup().visible();
  root=(ViewGroup)controller.get().findViewById(android.R.id.content).findViewWithTag("call-root");
  assertNotNull(root);
  // 570dp screen minus the native 24dp status and 48dp navigation areas.
  root.measure(View.MeasureSpec.makeMeasureSpec(320,View.MeasureSpec.EXACTLY),
    View.MeasureSpec.makeMeasureSpec(498,View.MeasureSpec.EXACTLY));root.layout(0,0,320,498);
  return controller.get();
 }
 private View tag(String value){View found=root.findViewWithTag(value);assertNotNull(value,found);return found;}
 @Test public void nativeBarAppearanceFollowsCurrentPaletteAfterWindowFocusReturns(){
  int legacy=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
  int modern=android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
  for(String style:CallThemes.IDS)for(boolean dark:new boolean[]{false,true}){
   prefs.edit().putBoolean("dark",dark).putBoolean("amoled",false).commit();
   CallScreenActivity activity=open(style,"audio","en","Dana");
   android.view.WindowInsetsController bars=activity.getWindow().getInsetsController();assertNotNull(bars);
   activity.getWindow().getDecorView().setSystemUiVisibility(dark?legacy:0);bars.setSystemBarsAppearance(dark?modern:0,modern);
   activity.onWindowFocusChanged(true);
   assertEquals(dark?0:legacy,activity.getWindow().getDecorView().getSystemUiVisibility()&legacy);
   assertEquals(dark?0:modern,bars.getSystemBarsAppearance()&modern);
   assertTrue(root.findViewWithTag("call-action-audio").isShown());
  }
 }
 @SuppressWarnings({"unchecked","rawtypes"})
 private void frameworkBarControl(android.view.WindowInsetsController controller,String kind,boolean granted)throws Exception{
  Class stateClass=Class.forName("android.view.InsetsState"),controlClass=Class.forName("android.view.InsetsSourceControl");
  Object state=ReflectionHelpers.callConstructor(stateClass);
  Rect display=new Rect(0,0,320,570);
  ReflectionHelpers.callInstanceMethod(state,"setDisplayFrame",from(Rect.class,display));
  int type=ReflectionHelpers.getStaticField(stateClass,"ITYPE_"+kind+"_BAR");
  Object source=ReflectionHelpers.callInstanceMethod(state,"getSource",from(int.class,type));
  boolean navigation="NAVIGATION".equals(kind);
  ReflectionHelpers.callInstanceMethod(source,"setFrame",from(Rect.class,navigation?new Rect(0,522,320,570):new Rect(0,0,320,24)));
  ReflectionHelpers.callInstanceMethod(source,"setVisible",from(boolean.class,true));
  ReflectionHelpers.callInstanceMethod(controller,"onStateChanged",from(stateClass,state));
  ReflectionHelpers.callInstanceMethod(controller,"onFrameChanged",from(Rect.class,display));
  Object controls=Array.newInstance(controlClass,granted?1:0);
  if(granted){
   Object control=ReflectionHelpers.callConstructor(controlClass,from(int.class,type),from((Class)Class.forName("android.view.SurfaceControl"),null),
     from(Point.class,new Point()),from(Insets.class,navigation?Insets.of(0,0,0,48):Insets.of(0,24,0,0)));
   Array.set(controls,0,control);
  }
  // Exercise the actual cached Android framework dispatch, not an app callback.
  ReflectionHelpers.callInstanceMethod(controller,"onControlsChanged",from((Class)controls.getClass(),controls));
 }
 private void idleMain(){Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();}
 @Test public void navigationControlReacquisitionRestoresFocusedPaletteWithoutAnotherFocusEvent()throws Exception{
  int legacy=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
  int modern=android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
  for(String style:CallThemes.IDS)for(int palette=0;palette<3;palette++){
   prefs.edit().putBoolean("dark",palette==1).putBoolean("amoled",palette==2).commit();
   CallScreenActivity activity=open(style,"normal","he","Dana");controller.windowFocusChanged(true);idleMain();
   assertTrue(activity.hasWindowFocus());android.view.WindowInsetsController bars=activity.getWindow().getInsetsController();
   boolean dark=palette!=0;
   frameworkBarControl(bars,"NAVIGATION",false);idleMain();
   activity.getWindow().getDecorView().setSystemUiVisibility(dark?legacy:0);bars.setSystemBarsAppearance(dark?modern:0,modern);
   frameworkBarControl(bars,"STATUS",true);idleMain();
   assertEquals("Status-only ownership must not trigger navigation repair",dark?modern:0,bars.getSystemBarsAppearance()&modern);
   frameworkBarControl(bars,"NAVIGATION",true);idleMain();
   assertEquals(dark?0:modern,bars.getSystemBarsAppearance()&modern);
   assertEquals(dark?0:legacy,activity.getWindow().getDecorView().getSystemUiVisibility()&legacy);
   CallThemes colors=new CallThemes(activity);
   assertEquals(colors.background,activity.getWindow().getStatusBarColor());
   assertEquals(colors.style==1?colors.surface:colors.background,activity.getWindow().getNavigationBarColor());
   // A replacement surface can keep exactly the same public controllable types.
   bars.setSystemBarsAppearance(dark?modern:0,modern);
   frameworkBarControl(bars,"NAVIGATION",true);idleMain();
   assertEquals(dark?0:modern,bars.getSystemBarsAppearance()&modern);
  }
 }
 @Test public void pausedOrDestroyedCallWindowDoesNotReapplyBarsOrRetainItsListener()throws Exception{
  CallScreenActivity activity=open("graphite","normal","en","Dana");controller.windowFocusChanged(true);idleMain();
  android.view.WindowInsetsController bars=activity.getWindow().getInsetsController();
  List<?> listeners=ReflectionHelpers.getField(bars,"mControllableInsetsChangedListeners");assertEquals(1,listeners.size());
  for(int i=0;i<4;i++)activity.onWindowFocusChanged(true);idleMain();assertEquals(1,listeners.size());
  int appearance=android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
  frameworkBarControl(bars,"NAVIGATION",true);frameworkBarControl(bars,"NAVIGATION",false);
  bars.setSystemBarsAppearance(0,appearance);idleMain();assertEquals("Revocation must cancel an alreadyqueued gain post",0,bars.getSystemBarsAppearance()&appearance);
  frameworkBarControl(bars,"NAVIGATION",true);controller.windowFocusChanged(false);
  bars.setSystemBarsAppearance(0,appearance);idleMain();assertEquals(0,bars.getSystemBarsAppearance()&appearance);
  controller.windowFocusChanged(true);idleMain();assertEquals(appearance,bars.getSystemBarsAppearance()&appearance);
  frameworkBarControl(bars,"NAVIGATION",true); // Queue the production post, then pause before it runs.
  controller.pause();bars.setSystemBarsAppearance(0,appearance);idleMain();assertEquals(0,bars.getSystemBarsAppearance()&appearance);
  frameworkBarControl(bars,"NAVIGATION",true);idleMain();assertEquals(0,bars.getSystemBarsAppearance()&appearance);
  controller.stop().destroy();controller=null;idleMain();assertEquals(0,listeners.size());
  frameworkBarControl(bars,"NAVIGATION",true);idleMain();assertEquals(0,bars.getSystemBarsAppearance()&appearance);
 }
 @Test @Config(sdk=26) public void android8CallWindowsRetainLegacyBarColorsWithoutLoadingApi30Observer(){
  int legacy=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
  for(String style:CallThemes.IDS)for(int palette=0;palette<3;palette++){
   prefs.edit().putBoolean("dark",palette==1).putBoolean("amoled",palette==2).commit();
   CallScreenActivity activity=open(style,"normal","he","Dana");controller.windowFocusChanged(true);idleMain();
   CallThemes colors=new CallThemes(activity);
   assertEquals(palette==0?legacy:0,activity.getWindow().getDecorView().getSystemUiVisibility()&legacy);
   assertEquals(colors.background,activity.getWindow().getStatusBarColor());
   assertEquals(colors.style==1?colors.surface:colors.background,activity.getWindow().getNavigationBarColor());
  }
 }
 private Rect bounds(View view){
  // TextView's single-line RTL scrolling can be enormous. Map its viewport,
  // rather than mistaking its internal text origin for the physical control.
  Rect rect=new Rect(view.getScrollX(),view.getScrollY(),view.getScrollX()+view.getWidth(),view.getScrollY()+view.getHeight());
  root.offsetDescendantRectToMyCoords(view,rect);return rect;
 }
 private void targetFits(View view){
  Rect rect=bounds(view);assertTrue(view.getTag()+" outside root: "+rect,rect.left>=0&&rect.top>=0&&rect.right<=root.getWidth()&&rect.bottom<=root.getHeight());
  assertTrue(view.getTag()+" narrower than48dp",view.getWidth()>=48);assertTrue(view.getTag()+" shorter than48dp",view.getHeight()>=48);
 }
 private void textFits(View view){
  if(!view.isShown())return;
  if(view instanceof TextView){TextView text=(TextView)view;if(text.length()>0){
   assertNotNull("Missing glyph layout "+text.getTag(),text.getLayout());
   int available=text.getHeight()-text.getCompoundPaddingTop()-text.getCompoundPaddingBottom();
   assertTrue("Clipped glyph rows "+text.getTag()+" '"+text.getText()+"' "+text.getLayout().getHeight()+"/"+available,text.getLayout().getHeight()<=available+1);
  }}
  if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++)textFits(((ViewGroup)view).getChildAt(i));
 }
 private void noAppBrand(View view){
  if(view instanceof TextView){String text=((TextView)view).getText().toString();assertFalse("Redundant call-screen brand: "+text,text.equals("DA CALLER")||text.equals("DA / 01")||text.startsWith("DA CALLER ·"));}
  if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++)noAppBrand(((ViewGroup)view).getChildAt(i));
 }

 @Test public void allFiveUnbrandedDesignsKeepLongCallerAndReachablePanelsAtLargeFont(){
  for(String style:CallThemes.IDS)for(String language:new String[]{"he","en"})for(String panel:PANELS){
   String name=language.equals("he")?"דנה לדוגמה — שם ארוך לבדיקת תצוגה":"Dana Example — Long display name for testing";
   open(style,panel,language,name);noAppBrand(root);targetFits(tag("call-end"));
   for(String action:new String[]{"more","audio","mute","keypad"})targetFits(tag("call-action-"+action));
   TextView caller=(TextView)tag("call-caller");assertEquals(name,caller.getText().toString());
   Rect barrier=bounds(tag("normal".equals(panel)?"call-dock":"call-sheet-"+panel));
   for(String value:new String[]{"call-caller","call-identity","call-timer"}){
    TextView text=(TextView)tag(value);if(text.isShown()&&text.length()>0){assertFalse(style+" "+panel+" covers "+value,Rect.intersects(bounds(text),barrier));textFits(text);}
   }
   textFits(tag("call-dock"));
  }
 }
 @Test public void nothingCallerStackHasTheSameHorizontalCenterAsGoogle(){
  for(String language:new String[]{"he","en"})for(String style:new String[]{"pixel","ivory"}){
   open(style,"normal",language,"Dana Example");
   for(String value:new String[]{"call-caller","call-identity","call-portrait","call-timer"})assertEquals(value,root.getWidth()/2f,bounds(tag(value)).exactCenterX(),1f);
   if(style.equals("ivory")){
    assertEquals(Gravity.CENTER,((TextView)tag("call-phase")).getGravity());
    assertEquals(I18n.text(controller.get(),"שיחה פעילה"),((TextView)tag("call-phase")).getText().toString());
    assertTrue(bounds(tag("call-portrait")).bottom<=bounds(tag("call-caller")).top);
    assertTrue(bounds(tag("call-identity")).bottom<=bounds(tag("call-phase")).top);
    assertTrue(bounds(tag("call-phase")).bottom<=bounds(tag("call-timer")).top);
   }
  }
 }
 @Test public void allFiveKeypadsRetainLargeDigitsAndGoogleRetainsBundledNunito650(){
  for(float scale:new float[]{1f,1.3f})for(boolean dark:new boolean[]{false,true})for(String style:CallThemes.IDS){
   RuntimeEnvironment.setFontScale(scale);prefs.edit().putBoolean("dark",dark).commit();
   CallScreenActivity activity=open(style,"keypad","en","Dana Example");
   for(char digit:"123456789*0#".toCharArray()){
    targetFits(tag("dtmf-"+digit));TextView number=(TextView)tag("dtmf-digit-"+digit);
    assertTrue(style+" keypad digit shrank",number.getTextSize()/activity.getResources().getDisplayMetrics().scaledDensity>=21.9f);
    if(style.equals("pixel")){
     assertEquals("'wght' 650",number.getFontVariationSettings());
     assertEquals("Google digits retained Nunito's ExtraLight default",650,number.getTypeface().getWeight());
     assertFalse("Google digits use synthetic bold",number.getPaint().isFakeBoldText());
     // A fresh Paint avoids copying the stale axis cache that caused the native defect.
     Paint expected=new Paint(number.getPaint().getFlags());expected.setTextSize(number.getTextSize());
     expected.setTypeface(Typeface.create(activity.getResources().getFont(R.font.nunito_round),650,false));expected.setFontVariationSettings("'wght' 650");
     assertEquals("Google digits lost Nunito glyph metrics",expected.measureText("0123456789*#"),number.getPaint().measureText("0123456789*#"),0.01f);
     assertEquals(expected.getFontMetrics().ascent,number.getPaint().getFontMetrics().ascent,0.01f);
    }else assertEquals("'wght' 600",number.getFontVariationSettings());
   }
  }
 }
 @Test public void removingAppBrandDoesNotRemoveARealContactNamedDaCaller(){
  open("ivory","normal","en","DA CALLER");assertEquals("DA CALLER",((TextView)tag("call-caller")).getText().toString());
  assertEquals("Actual caller initials are not application branding","DA",((TextView)tag("call-initials")).getText().toString());
  assertEquals("050-123-4567",((TextView)tag("call-identity")).getText().toString());
  assertEquals("00:11",((TextView)tag("call-timer")).getText().toString());
 }
}
