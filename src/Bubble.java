package org.manoonchai.kanatan;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.view.*;
import android.widget.*;
import java.util.Locale;

/**
 * Floating control for use with a physical keyboard. It fills the transparent IME window and draws a
 * circle docked to a side edge, or a pill when dropped away from the edges. The service makes only
 * {@link #touchable()} accept touches, so no overlay permission is required.
 */
final class Bubble extends FrameLayout {
    static final String ENABLED="bubble";
    private static final int LEFT=0, RIGHT=1, FLOAT=2;
    private final Layouts layouts;
    private final SharedPreferences prefs;
    private final Runnable setup,picker;
    private final int surface,ink,accent,line;
    private final Handle handle;
    private final ScrollView menu;
    private final LinearLayout items;
    private final Rect handleAt=new Rect(), menuAt=new Rect();
    private boolean glide;

    Bubble(Context context,Layouts layouts,SharedPreferences prefs,Runnable setup,Runnable picker) {
        super(context);
        this.layouts=layouts;
        this.prefs=prefs;
        this.setup=setup;
        this.picker=picker;
        boolean night=night(context);
        surface=night?0xff2b2d33:0xfffafaff;
        ink=night?0xffe4e2e9:0xff1b1b21;
        accent=night?0xffb4c5ff:0xff485d92;
        line=night?0xff4a4c54:0xffd9d9e3;
        setClipChildren(false);
        handle=new Handle(context);
        addView(handle,new LayoutParams(-2,-2));
        items=new LinearLayout(context);
        items.setOrientation(LinearLayout.VERTICAL);
        items.setPadding(0,dp(8),0,dp(8));
        menu=new ScrollView(context);
        menu.setBackground(shape(20));
        menu.setClipToOutline(true);
        menu.setElevation(dp(6));
        menu.setVisibility(GONE);
        menu.addView(items);
        addView(menu,new LayoutParams(dp(264),-2));
        refresh();
    }

    static boolean night(Context context) {
        return (context.getResources().getConfiguration().uiMode
            & Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
    }

    static String title(String name) { return name.replaceFirst("(?i)\\.kcm$",""); }

    static String label(String name) {
        if (Config.EN.equals(name)) return "EN";
        if (Config.TH.equals(name)) return "TH";
        String title=title(name);
        return title.substring(0,title.offsetByCodePoints(0,Math.min(2,title.codePointCount(0,title.length()))))
            .toUpperCase(Locale.ROOT);
    }

    private int dp(float value) { return Math.round(value*getResources().getDisplayMetrics().density); }

    private GradientDrawable shape(int radius) {
        GradientDrawable shape=new GradientDrawable();
        shape.setColor(surface);
        shape.setCornerRadius(dp(radius));
        return shape;
    }

    private TextView text(String value,int size,Runnable action) {
        TextView view=new TextView(getContext());
        view.setText(value);
        view.setTextColor(ink);
        view.setTextSize(size);
        view.setSingleLine();
        view.setEllipsize(android.text.TextUtils.TruncateAt.END);
        view.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable mask=new GradientDrawable();
        mask.setColor(-1);
        view.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(line),null,mask));
        view.setOnClickListener(v->action.run());
        return view;
    }

    private void divider(LinearLayout parent,int width,int height,int x,int y) {
        View view=new View(getContext());
        view.setBackgroundColor(line);
        LinearLayout.LayoutParams at=new LinearLayout.LayoutParams(width,height);
        at.setMargins(x,y,x,y);
        parent.addView(view,at);
    }

    /** Rebuild after the active layout or the dock changes. */
    void refresh() {
        String active=layouts.active();
        handle.removeAllViews();
        boolean floating=prefs.getInt("bubbleSide",LEFT)==FLOAT;
        TextView main=text(floating?"\u2630":label(active),floating?18:17,this::toggleMenu);
        main.setGravity(Gravity.CENTER);
        main.setContentDescription("Kanatan menu, "+title(active));
        if (!floating) main.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        handle.addView(main,new LinearLayout.LayoutParams(dp(56),dp(56)));
        if (floating) {
            divider(handle,dp(1),dp(24),0,0);
            TextView name=text(title(active),16,layouts::cycle);
            name.setContentDescription("Next layout, now "+title(active));
            name.setPadding(dp(16),0,dp(20),0);
            name.setMaxWidth(dp(200));
            handle.addView(name,new LinearLayout.LayoutParams(-2,dp(56)));
        }
        requestLayout();
    }

    private void toggleMenu() { if (!closeMenu()) openMenu(); }

    private void item(String value,boolean selected,Runnable action) {
        TextView row=text(value,16,()->{ closeMenu(); action.run(); });
        row.setPadding(dp(20),0,dp(20),0);
        if (selected) {
            row.setTextColor(accent);
            row.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        }
        row.setSelected(selected);
        row.setTag(value);
        items.addView(row,new LinearLayout.LayoutParams(-1,dp(48)));
    }

    void openMenu() {
        items.removeAllViews();
        String active=layouts.active();
        for (String name:layouts.enabled()) item(title(name),name.equals(active),()->{ layouts.select(name); refresh(); });
        divider(items,-1,dp(1),0,dp(8));
        item("Kanatan settings",false,setup);
        item("Switch keyboard",false,picker);
        menu.scrollTo(0,0);
        menu.setVisibility(VISIBLE);
        requestLayout();
    }

    boolean closeMenu() {
        if (menu.getVisibility()!=VISIBLE) return false;
        menu.setVisibility(GONE);
        requestLayout();
        return true;
    }

    View menuItem(String value) { return items.findViewWithTag(value); }
    Rect menuBounds() { return new Rect(menuAt); }
    Rect handle() { return new Rect(handleAt); }

    /** The menu takes the whole window so that a tap outside closes it. */
    Rect touchable() {
        return menu.getVisibility()==VISIBLE?new Rect(0,0,getWidth(),getHeight()):handle();
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (menu.getVisibility()!=VISIBLE) return false;
        if (event.getActionMasked()==MotionEvent.ACTION_UP) closeMenu();
        return true;
    }

    @Override protected void onMeasure(int width,int height) {
        // The IME window wraps its content. Claim all the height it offers.
        super.onMeasure(width,MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(height),MeasureSpec.EXACTLY));
    }

    private Rect safe() {
        Rect area=new Rect(0,0,getWidth(),getHeight());
        WindowInsets insets=getRootWindowInsets();
        if (insets!=null) {
            area.left+=insets.getSystemWindowInsetLeft();
            area.right-=insets.getSystemWindowInsetRight();
            if (Build.VERSION.SDK_INT>=28 && insets.getDisplayCutout()!=null) {
                area.left=Math.max(area.left,insets.getDisplayCutout().getSafeInsetLeft());
                area.right=Math.min(area.right,getWidth()-insets.getDisplayCutout().getSafeInsetRight());
            }
        }
        area.inset(dp(8),dp(8));
        return area;
    }

    private static int clamp(int value,int low,int high) { return Math.max(low,Math.min(value,high)); }

    @Override protected void onLayout(boolean changed,int l,int t,int r,int b) {
        super.onLayout(changed,l,t,r,b);
        Rect safe=safe();
        int w=handle.getMeasuredWidth(), h=handle.getMeasuredHeight(), side=prefs.getInt("bubbleSide",LEFT);
        int x=side==LEFT?safe.left:side==RIGHT?safe.right-w:Math.round(prefs.getFloat("bubbleX",.5f)*getWidth()-w/2f);
        x=clamp(x,safe.left,safe.right-w);
        int y=clamp(Math.round(prefs.getFloat("bubbleY",.5f)*getHeight()-h/2f),safe.top,safe.bottom-h);
        handleAt.set(x,y,x+w,y+h);
        if (!handle.dragging) {
            handle.animate().cancel();
            if (glide) handle.animate().x(x).y(y).setDuration(180);
            else { handle.setX(x); handle.setY(y); }
            glide=false;
        }
        if (menu.getVisibility()!=VISIBLE) return;
        int gap=dp(8), mw=menu.getMeasuredWidth(), mh=Math.min(menu.getMeasuredHeight(),safe.height());
        int mx=clamp(x,safe.left,safe.right-mw), my;
        if (y-gap-mh>=safe.top) my=y-gap-mh;
        else if (y+h+gap+mh<=safe.bottom) my=y+h+gap;
        else {
            // Short windows, such as a phone in landscape: open beside the handle.
            my=clamp(y+h/2-mh/2,safe.top,safe.bottom-mh);
            mx=x+w+gap+mw<=safe.right?x+w+gap:Math.max(safe.left,x-gap-mw);
        }
        menu.layout(mx,my,mx+mw,my+mh);
        menuAt.set(mx,my,mx+mw,my+mh);
    }

    private final class Handle extends LinearLayout {
        private final int slop;
        private float downX,downY,startX,startY;
        boolean dragging;

        Handle(Context context) {
            super(context);
            slop=ViewConfiguration.get(context).getScaledTouchSlop();
            setGravity(Gravity.CENTER_VERTICAL);
            setBackground(shape(28));
            setClipToOutline(true);
            setElevation(dp(6));
        }

        /** Buttons keep their clicks until the finger moves far enough to be a drag. */
        @Override public boolean onInterceptTouchEvent(MotionEvent event) { return track(event); }
        @Override public boolean onTouchEvent(MotionEvent event) { track(event); return true; }

        private boolean track(MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX=event.getRawX();
                    downY=event.getRawY();
                    startX=getX();
                    startY=getY();
                    dragging=false;
                    break;
                case MotionEvent.ACTION_MOVE:
                    float dx=event.getRawX()-downX, dy=event.getRawY()-downY;
                    if (!dragging && Math.hypot(dx,dy)>slop) {
                        dragging=true;
                        animate().cancel();
                        closeMenu();
                    }
                    if (dragging) { setX(startX+dx); setY(startY+dy); }
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (dragging) drop();
                    break;
            }
            return dragging;
        }

        private void drop() {
            dragging=false;
            float left=getX(), right=left+getWidth(), center=(left+right)/2, full=Bubble.this.getWidth();
            int edge=dp(32);
            int side=left<edge && center<=full/2?LEFT:right>full-edge && center>=full/2?RIGHT:FLOAT;
            float y=(getY()+getHeight()/2f)/Bubble.this.getHeight();
            prefs.edit().putInt("bubbleSide",side).putFloat("bubbleX",Math.max(0,Math.min(1,center/full)))
                .putFloat("bubbleY",Math.max(0,Math.min(1,y))).apply();
            glide=true;
            refresh();
        }
    }
}
