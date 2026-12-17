package org.manoonchai.kanatan;

import android.app.Instrumentation;
import android.os.*;
import android.view.KeyEvent;
import android.view.inputmethod.BaseInputConnection;
import java.util.*;
import static android.view.KeyEvent.*;

public class HardwareTest extends Instrumentation {
    @Override public void onCreate(Bundle args) { start(); }
    private final List<KeyEvent> events = new ArrayList<>();
    private KeyEvent key(int scan, int code, int action, long t) {
        return new KeyEvent(t,t,action,code,0,0,7,scan);
    }
    private void check(boolean result) {
        if (!result) throw new AssertionError("Events: "+events);
    }
    private void layoutFiles() {
        android.content.Context ctx=getTargetContext();
        java.io.File dir=ctx.getDir("layout-tests",0);
        android.content.SharedPreferences prefs=ctx.getSharedPreferences("layout-tests",0);
        prefs.edit().clear().apply();
        for (java.io.File file:dir.listFiles()) file.delete();
        Layouts files=new Layouts(ctx,dir,prefs);
        String text=files.read(Config.EN);
        check(files.names().size()==2 && files.active().equals(Config.EN));
        for (String bad:new String[]{"../x.kcm","a/b","   ",".kcm","x\\y"}) {
            try { Layouts.normalize(bad); throw new AssertionError(bad); }
            catch (IllegalArgumentException expected) {}
        }
        String extra=Layouts.normalize("Custom");
        files.add(extra,text.replace("base: 'a'","base: 'x'"));
        check(new java.io.File(dir,"Custom.kcm").isFile());
        check(files.active().equals(extra) && files.names().size()==3);
        check("x".equals(Kcm.parse(files.read(extra)).text(30,"base")));
        try { files.add("CUSTOM.kcm",text); throw new AssertionError(); }
        catch (IllegalArgumentException expected) {}
        try { files.save(extra,"bad"); throw new AssertionError(); }
        catch (IllegalArgumentException expected) {}
        check("x".equals(Kcm.parse(files.read(extra)).text(30,"base")));
        check(files.cycle().equals(Config.EN) && files.cycle().equals(Config.TH));
        files.change(Config.TH,false,false);
        check(files.cycle().equals(extra));
        files.change(extra,false,true);
        check(!new java.io.File(dir,extra).exists() && files.active().equals(Config.EN));
        try { files.change(Config.EN,false,true); throw new AssertionError(); }
        catch (IllegalArgumentException expected) {}
        files.select(Config.TH);
        files.change(Config.EN,false,true);
        files=new Layouts(ctx,dir,prefs);
        check(files.active().equals(Config.TH) && files.names().size()==1 && files.cycle()==null);
        check(!files.shortcuts().isEmpty());
        files.add(Config.EN,text);
        check(files.names().size()==2);
    }
    private static void layout(Bubble b,int w,int h) {
        b.measure(android.view.View.MeasureSpec.makeMeasureSpec(w,android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(h,android.view.View.MeasureSpec.AT_MOST));
        b.layout(0,0,w,h);
    }
    private static void drag(Bubble b,int w,int h,float toX,float toY) {
        android.graphics.Rect r=b.handle();
        long t=SystemClock.uptimeMillis();
        float[][] points={{r.exactCenterX(),r.exactCenterY()},{(r.exactCenterX()+toX)/2,(r.exactCenterY()+toY)/2},{toX,toY},{toX,toY}};
        int[] actions={0,2,2,1};
        for (int i=0;i<4;i++) {
            android.view.MotionEvent e=android.view.MotionEvent.obtain(t,t+i*20,actions[i],points[i][0],points[i][1],0);
            b.dispatchTouchEvent(e);
            e.recycle();
        }
        layout(b,w,h);
    }
    private void bubble() {
        check("EN".equals(Bubble.label(Config.EN)) && "TH".equals(Bubble.label(Config.TH)));
        check("DV".equals(Bubble.label("dvorak.kcm")) && "X".equals(Bubble.label("x.kcm")));
        check("dvorak".equals(Bubble.title("dvorak.kcm")));
        android.content.Context ctx=getTargetContext();
        java.io.File dir=ctx.getDir("layout-tests",0);
        android.content.SharedPreferences prefs=ctx.getSharedPreferences("layout-tests",0);
        prefs.edit().clear().apply();
        for (java.io.File file:dir.listFiles()) file.delete();
        Layouts files=new Layouts(ctx,dir,prefs);
        int[] clicks={0,0};
        for (int[] size:new int[][]{{1080,2264},{2264,900}}) {
            int w=size[0], h=size[1];
            prefs.edit().remove("bubbleSide").remove("bubbleX").remove("bubbleY").apply();
            files.select(Config.EN);
            Bubble b=new Bubble(ctx,files,prefs,()->clicks[0]++,()->clicks[1]++);
            layout(b,w,h);
            // Fills the window, but only the docked circle is touchable.
            check(b.getMeasuredHeight()==h);
            android.graphics.Rect r=b.touchable();
            check(r.width()==r.height() && r.left>0 && r.right<w/2 && Math.abs(r.centerY()-h/2)<2);
            // Open middle: expands to a pill and reports the new area.
            drag(b,w,h,w/2f,h/4f);
            r=b.touchable();
            check(r.width()>r.height() && r.left>0 && r.right<w && Math.abs(r.centerY()-h/4)<3);
            // Right edge, past the corner: docks fully on screen.
            drag(b,w,h,w,h+500);
            r=b.touchable();
            check(r.width()==r.height() && r.left>w/2 && r.right<w && r.bottom<h);
            // A new view and a rotated window keep the dock.
            Bubble again=new Bubble(ctx,files,prefs,()->{},()->{});
            layout(again,h,w);
            r=again.touchable();
            check(r.left>h/2 && r.right<h && r.bottom<w && r.top>0);
            // Menu: takes all touches, stays on screen and selects a layout.
            check(!b.closeMenu());
            b.openMenu();
            layout(b,w,h);
            check(b.touchable().equals(new android.graphics.Rect(0,0,w,h)));
            android.graphics.Rect m=b.menuBounds();
            check(m.left>=0 && m.top>=0 && m.right<=w && m.bottom<=h && !android.graphics.Rect.intersects(m,b.handle()));
            check(b.menuItem("manoonchai").performClick());
            check(files.active().equals(Config.TH) && !b.closeMenu());
            b.openMenu();
            check(b.menuItem("Kanatan settings").performClick() && !b.closeMenu());
            b.openMenu();
            check(b.menuItem("Switch keyboard").performClick() && !b.closeMenu());
            b.openMenu();
            check(b.closeMenu());
        }
        check(clicks[0]==2 && clicks[1]==2);
    }
    private void test() {
        layoutFiles();
        bubble();
        check(KeyboardService.nextIndex(2,0)==1 && KeyboardService.nextIndex(2,1)==0);
        check(KeyboardService.nextIndex(3,1)==2 && KeyboardService.nextIndex(1,0)==0);
        int[] clicks = {0,0};
        android.widget.LinearLayout row = KeyboardService.shortcuts(getTargetContext(),
            () -> clicks[0]++, () -> clicks[1]++);
        check(row.getChildCount() == 2);
        row.getChildAt(0).performClick();
        row.getChildAt(1).performClick();
        check(clicks[0] == 1 && clicks[1] == 1);
        Kcm en=Kcm.parse(Config.bundled(getTargetContext(),Config.EN));
        Kcm th=Kcm.parse(Config.bundled(getTargetContext(),Config.TH));
        StringBuilder text=new StringBuilder();
        BaseInputConnection sink = new BaseInputConnection(new android.view.View(getTargetContext()),false) {
            @Override public boolean commitText(CharSequence value,int cursor) { text.append(value); return true; }
            @Override public boolean sendKeyEvent(KeyEvent event) { events.add(event); return true; }
        };
        PhysicalKeys p = new PhysicalKeys(() -> sink,new Handler(Looper.getMainLooper()),Kanata.parse(Config.bundled(getTargetContext())),en,th);
        p.raw=true;
        long t = SystemClock.uptimeMillis();
        check(p.down(key(31,KEYCODE_R,ACTION_DOWN,t)));
        check(p.down(key(32,KEYCODE_S,ACTION_DOWN,t+24)));
        check(p.down(key(35,KEYCODE_M,ACTION_DOWN,t+35)));
        check(p.up(key(35,KEYCODE_M,ACTION_UP,t+65)));
        check(p.down(key(47,KEYCODE_D,ACTION_DOWN,t+80)));
        check(p.up(key(31,KEYCODE_R,ACTION_UP,t+100)));
        check(p.up(key(47,KEYCODE_D,ACTION_UP,t+101)));
        check(p.up(key(32,KEYCODE_S,ACTION_UP,t+102)));
        check(events.size()==4 && events.get(0).getKeyCode()==KEYCODE_DPAD_LEFT
            && events.get(1).getAction()==ACTION_UP && events.get(2).isCtrlPressed()
            && events.get(2).getKeyCode()==KEYCODE_V && events.get(3).getAction()==ACTION_UP);
        check(!p.down(key(35,KEYCODE_M,ACTION_DOWN,t+105)));
        check(p.down(key(31,KEYCODE_R,ACTION_DOWN,t+400)));
        check(p.up(key(31,KEYCODE_R,ACTION_UP,t+420)));
        check(events.size()==6 && events.get(4).getKeyCode()==KEYCODE_R);
        events.clear();
        t += 900;
        for (int scan : new int[]{33,30,32,31}) check(p.down(key(scan,KEYCODE_A,ACTION_DOWN,t++)));
        check(events.size()==1 && events.get(0).getKeyCode()==KEYCODE_DEL && events.get(0).isAltPressed());
        for (int scan : new int[]{30,33,31,32}) check(p.up(key(scan,KEYCODE_A,ACTION_UP,t++)));
        check(events.size()==2 && events.get(1).getAction()==ACTION_UP);
        t += 300;
        for (int scan : new int[]{31,30,32}) check(p.down(key(scan,KEYCODE_A,ACTION_DOWN,t++)));
        check(p.down(key(38,KEYCODE_I,ACTION_DOWN,t++)));
        check(events.get(2).isAltPressed() && events.get(2).getKeyCode()==KEYCODE_DPAD_RIGHT);
        for (int scan : new int[]{38,31,32,30}) check(p.up(key(scan,KEYCODE_A,ACTION_UP,t++)));
        t += 300;
        for (int scan : new int[]{31,32,33}) check(p.down(key(scan,KEYCODE_A,ACTION_DOWN,t++)));
        for (int scan : new int[]{33,31,32}) check(p.up(key(scan,KEYCODE_A,ACTION_UP,t++)));
        check(events.get(4).getKeyCode()==KEYCODE_DEL && !events.get(4).isAltPressed());
        int[][] taps = {{42,KEYCODE_9,1},{54,KEYCODE_0,1},{125,KEYCODE_MINUS,0},
            {56,KEYCODE_MINUS,1},{58,KEYCODE_ESCAPE,0},{126,KEYCODE_DEL,0},
            {92,KEYCODE_DEL,0},{93,KEYCODE_DEL,0},{94,KEYCODE_MINUS,1},{43,KEYCODE_ENTER,0},
            {25,KEYCODE_SEMICOLON,1},{40,KEYCODE_APOSTROPHE,1}};
        for (int[] value : taps) {
            events.clear();
            check(p.down(key(value[0],KEYCODE_UNKNOWN,ACTION_DOWN,t++)));
            check(p.up(key(value[0],KEYCODE_UNKNOWN,ACTION_UP,t++)));
            check(events.size()==2 && events.get(0).getKeyCode()==value[1]
                && events.get(0).isShiftPressed()==(value[2]==1));
        }
        events.clear();
        check(p.down(key(42,KEYCODE_SHIFT_LEFT,ACTION_DOWN,t++)));
        check(p.down(key(25,KEYCODE_P,ACTION_DOWN,t++)));
        check(p.up(key(25,KEYCODE_P,ACTION_UP,t++)));
        check(p.up(key(42,KEYCODE_SHIFT_LEFT,ACTION_UP,t++)));
        check(events.size()==2 && events.get(0).getKeyCode()==KEYCODE_SEMICOLON && !events.get(0).isShiftPressed());
        events.clear();
        check(p.down(key(58,KEYCODE_ALT_RIGHT,ACTION_DOWN,t++)));
        check(p.down(key(35,KEYCODE_M,ACTION_DOWN,t++)));
        check(events.size()==1 && events.get(0).isMetaPressed());
        check(p.up(key(35,KEYCODE_M,ACTION_UP,t++)));
        check(p.up(key(58,KEYCODE_ALT_RIGHT,ACTION_UP,t++)));
        check(events.size()==2);
        p.cancel();
        events.clear();
        PhysicalKeys standalone=new PhysicalKeys(() -> sink,new Handler(Looper.getMainLooper()),
            Kanata.parse(Config.bundled(getTargetContext())),en,th);
        t+=500;
        check(standalone.down(key(31,KEYCODE_S,ACTION_DOWN,t++)));
        check(standalone.up(key(31,KEYCODE_S,ACTION_UP,t++)));
        check(standalone.down(key(18,KEYCODE_E,ACTION_DOWN,t++)));
        check(standalone.down(KeyEvent.changeTimeRepeat(key(18,KEYCODE_E,ACTION_DOWN,t),t++,1)));
        check(standalone.up(key(18,KEYCODE_E,ACTION_UP,t++)));
        check(standalone.down(key(25,KEYCODE_P,ACTION_DOWN,t++)));
        check(standalone.up(key(25,KEYCODE_P,ACTION_UP,t++)));
        check(text.toString().equals("rff:"));
        standalone.custom=true;
        t+=500;
        check(standalone.down(key(30,KEYCODE_A,ACTION_DOWN,t++)));
        check(standalone.up(key(30,KEYCODE_A,ACTION_UP,t++)));
        check(standalone.down(key(42,KEYCODE_SHIFT_LEFT,ACTION_DOWN,t++)));
        check(standalone.down(key(30,KEYCODE_A,ACTION_DOWN,t++)));
        check(standalone.up(key(30,KEYCODE_A,ACTION_UP,t++)));
        check(standalone.up(key(42,KEYCODE_SHIFT_LEFT,ACTION_UP,t++)));
        check(standalone.down(key(18,KEYCODE_E,ACTION_DOWN,t++)));
        check(standalone.up(key(18,KEYCODE_E,ACTION_UP,t++)));
        check(text.toString().equals("rff:งษห"));
        // Thai text uses physical E, while Ctrl+E follows English Colemak F.
        check(standalone.down(new KeyEvent(t,t++,ACTION_DOWN,KEYCODE_E,0,META_CTRL_ON,7,18)));
        check(standalone.up(key(18,KEYCODE_E,ACTION_UP,t++)));
        check(events.size()==2 && events.get(0).getKeyCode()==KEYCODE_F && events.get(0).isCtrlPressed());
        events.clear();
        t+=500;
        check(standalone.down(key(31,KEYCODE_S,ACTION_DOWN,t++)));
        check(standalone.down(key(32,KEYCODE_D,ACTION_DOWN,t++)));
        check(standalone.down(key(35,KEYCODE_H,ACTION_DOWN,t++)));
        check(events.size()==1 && events.get(0).getKeyCode()==KEYCODE_DPAD_LEFT);
        standalone.cancel();
        android.content.Context ctx=getTargetContext();
        android.content.SharedPreferences prefs=KeyboardService.preferences(ctx);
        String saved=prefs.getString(Config.KEY,null);
        String alternate=Config.bundled(ctx).replace("(s d)","(j k)").replace("h left","h home");
        try {
            Config.apply(ctx,alternate);
            try { Config.apply(ctx,alternate+"(include invalid)"); throw new AssertionError(); }
            catch (IllegalArgumentException expected) { check(Config.source(ctx).equals(alternate)); }
            PhysicalKeys custom=new PhysicalKeys(() -> sink,new Handler(Looper.getMainLooper()),
                Kanata.parse(Config.source(ctx)),en,th);
            events.clear();
            check(custom.down(key(36,KEYCODE_N,ACTION_DOWN,t++)));
            check(custom.down(key(37,KEYCODE_E,ACTION_DOWN,t++)));
            check(custom.down(key(35,KEYCODE_M,ACTION_DOWN,t++)));
            check(events.size()==1 && events.get(0).getKeyCode()==KEYCODE_MOVE_HOME);
            custom.cancel();
        } finally {
            prefs.edit().putString(Config.KEY,saved).apply();
        }
    }
    @Override public void onStart() {
        Bundle b = new Bundle();
        runOnMainSync(() -> {
            try { test(); b.putString("result","PASS"); }
            catch (Throwable e) { b.putString("result",e.toString()); }
        });
        finish(-1,b);
    }
}
