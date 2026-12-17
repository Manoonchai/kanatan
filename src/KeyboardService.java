package org.manoonchai.kanatan;

import android.content.SharedPreferences;
import android.inputmethodservice.InputMethodService;
import android.hardware.input.InputManager;
import android.os.Build;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.view.inputmethod.InputMethodSubtype;

/** Hardware IME with a minimal escape hatch when the physical keyboard is absent. */
public class KeyboardService extends InputMethodService {
    /** The bubble replaces the two-button panel while an external keyboard is attached. */
    private Bubble bubble;
    private boolean closedMenu;
    private boolean attached;
    private boolean custom;
    private Layouts layouts;
    private Kanata config;
    private Kcm english,activeMap;
    private void loadConfig() {
        clearChords();
        config=preferences(this).getBoolean("chords",true)?Kanata.parse(Config.source(this)):new Kanata();
        english=Kcm.parse(layouts.shortcuts());
        String name=layouts.active();
        custom=!Config.EN.equals(name);
        activeMap=custom?Kcm.parse(layouts.read(name)):english;
    }
    private final SharedPreferences.OnSharedPreferenceChangeListener changes = (p,key) -> {
        if (Config.KEY.equals(key) || Layouts.REVISION.equals(key) || "chords".equals(key)) {
            loadConfig();
            if (bubble!=null) bubble.refresh();
        }
        if (Config.KEY.equals(key) || Bubble.ENABLED.equals(key)) detectKeyboard();
    };

    static SharedPreferences preferences(android.content.Context context) {
        return context.getSharedPreferences("keyboard", MODE_PRIVATE);
    }

    /** Android turns on only one language by default. Turn on both once, then respect the user's choice. */
    static void enableLanguages(android.content.Context context) {
        SharedPreferences saved = preferences(context);
        if (Build.VERSION.SDK_INT < 34 || saved.getBoolean("explicitLanguagesV2", false)) return;
        InputMethodManager manager = (InputMethodManager) context.getSystemService(INPUT_METHOD_SERVICE);
        for (InputMethodInfo info : manager.getEnabledInputMethodList()) {
            if (!info.getPackageName().equals(context.getPackageName())) continue;
            int[] all = new int[info.getSubtypeCount()];
            for (int i = 0; i < all.length; i++) all[i] = info.getSubtypeAt(i).hashCode();
            manager.setExplicitlyEnabledInputMethodSubtypes(info.getId(), all);
            saved.edit().putBoolean("explicitLanguagesV2", true).apply();
        }
    }

    @Override public void onCreate() {
        super.onCreate();
        layouts=new Layouts(this);
        loadConfig();
        preferences(this).registerOnSharedPreferenceChangeListener(changes);
        enableLanguages(this);
        ((InputManager) getSystemService(INPUT_SERVICE)).registerInputDeviceListener(devices,chordHandler);
        detectKeyboard();
    }

    @Override public View onCreateInputView() {
        Runnable setup=() -> startActivity(new android.content.Intent(this, Setup.class)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK | android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP));
        Runnable picker=() -> manager().showInputMethodPicker();
        bubble=attached?new Bubble(this,layouts,preferences(this),setup,picker):null;
        android.view.Window window=getWindow().getWindow();
        window.setLayout(-1,bubble!=null?-1:-2);
        if (Build.VERSION.SDK_INT>=30) {
            // Android draws hide and switch buttons for the IME. They would float over the app.
            android.view.WindowInsetsController bars=window.getInsetsController();
            int strip=android.view.WindowInsets.Type.captionBar();
            if (bubble!=null) bars.hide(strip); else bars.show(strip);
            int light=android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            bars.setSystemBarsAppearance(Bubble.night(this)?0:light,light);
        }
        return bubble!=null?bubble:shortcuts(this,setup,picker);
    }

    private final InputManager.InputDeviceListener devices=new InputManager.InputDeviceListener() {
        @Override public void onInputDeviceAdded(int id) { detectKeyboard(); }
        @Override public void onInputDeviceRemoved(int id) { detectKeyboard(); }
        @Override public void onInputDeviceChanged(int id) { detectKeyboard(); }
    };

    private boolean external(InputDevice device) {
        return device!=null && (Build.VERSION.SDK_INT>=29?device.isExternal():!device.isVirtual())
            && device.supportsSource(InputDevice.SOURCE_KEYBOARD)
            && device.getKeyboardType()==InputDevice.KEYBOARD_TYPE_ALPHABETIC
            && !config.excluded.contains(device.getName());
    }

    private void detectKeyboard() {
        boolean now=false;
        if (preferences(this).getBoolean(Bubble.ENABLED,true))
            for (int id:InputDevice.getDeviceIds()) now|=external(InputDevice.getDevice(id));
        if (now==attached) return;
        attached=now;
        if (bubble!=null || isInputViewShown()) setInputView(onCreateInputView());
        updateInputViewShown();
        if (attached && declined) requestShow();
    }

    /** Android hides input views while a hardware keyboard is open unless the user changes a setting. */
    @Override public boolean onEvaluateInputViewShown() {
        return super.onEvaluateInputViewShown() || attached;
    }

    /** Report zero keyboard height so apps keep their size, and let touches through around the bubble. */
    @Override public void onComputeInsets(Insets out) {
        super.onComputeInsets(out);
        if (bubble==null || !bubble.isAttachedToWindow() || !isInputViewShown()) return;
        out.contentTopInsets=out.visibleTopInsets=getWindow().getWindow().getDecorView().getHeight();
        out.touchableInsets=Insets.TOUCHABLE_INSETS_REGION;
        android.graphics.Rect area=bubble.touchable();
        int[] at=new int[2];
        bubble.getLocationInWindow(at);
        area.offset(at[0],at[1]);
        out.touchableRegion.set(area);
    }

    /** Typing brings the bubble back in fields that did not ask for a keyboard. */
    private void showBubble(KeyEvent event) {
        if (!attached || event.getRepeatCount()>0 || !(event.isPrintingKey() || event.getKeyCode()==KeyEvent.KEYCODE_SPACE)
                || !external(event.getDevice())) return;
        if (bubble!=null) bubble.closeMenu();
        EditorInfo editor=getCurrentInputEditorInfo();
        if (!isInputViewShown() && editor!=null && editor.inputType!=android.text.InputType.TYPE_NULL) requestShow();
    }

    /** True when the app asked for the keyboard while there was nothing to show. */
    private boolean declined;
    @Override public boolean onShowInputRequested(int flags,boolean configChange) {
        boolean show=super.onShowInputRequested(flags,configChange);
        declined=!show;
        return show;
    }

    private void requestShow() {
        if (Build.VERSION.SDK_INT>=28) {
            // Android still records a declined request as shown and would ignore the next one.
            if (declined) requestHideSelf(0);
            requestShowSelf(0);
        } else manager().showSoftInputFromInputMethod(getWindow().getWindow().getAttributes().token,0);
        declined=false;
    }

    static android.widget.LinearLayout shortcuts(android.content.Context context, Runnable setup, Runnable picker) {
        android.widget.LinearLayout row = new android.widget.LinearLayout(context);
        int pad = (int)(8 * context.getResources().getDisplayMetrics().density);
        row.setPadding(pad,pad,pad,pad);
        row.setBackgroundColor(Bubble.night(context)?0xff1b1b21:0xffededf4);
        // Android 15 and later draw navigation and keyboard buttons over the bottom of the panel.
        row.setOnApplyWindowInsetsListener((v,insets) -> {
            v.setPadding(pad,pad,pad,pad+insets.getSystemWindowInsetBottom());
            return insets;
        });
        addButton(row, "Kanatan", setup);
        addButton(row, "Switch keyboard", picker);
        return row;
    }

    private static void addButton(android.widget.LinearLayout row, String label, Runnable action) {
        android.widget.Button button = new android.widget.Button(row.getContext());
        button.setAllCaps(false);
        button.setText(label);
        button.setOnClickListener(v -> action.run());
        row.addView(button, new android.widget.LinearLayout.LayoutParams(0, -2, 1));
    }

    @Override public boolean onEvaluateFullscreenMode() { return false; }

    @Override protected void onCurrentInputMethodSubtypeChanged(InputMethodSubtype subtype) {
        super.onCurrentInputMethodSubtypeChanged(subtype);
        if (subtype==null || layouts==null) return;
        String name=thai(subtype)?Config.TH:Config.EN;
        if (layouts.enabled().contains(name)) layouts.select(name);
    }

    private InputMethodManager manager() { return (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE); }

    private static boolean thai(InputMethodSubtype subtype) { return subtype.getLanguageTag().startsWith("th")
        || subtype.getLocale().startsWith("th"); }

    static int nextIndex(int size, int current) {
        return size == 0 ? -1 : (current + 1) % size;
    }

    private boolean toggleLanguage() {
        String name=layouts.cycle();
        if (name==null) return false;
        if (bubble==null || !isInputViewShown()) android.widget.Toast.makeText(this,name,android.widget.Toast.LENGTH_SHORT).show();
        return true;
    }

    private final java.util.Set<Integer> languageKeys = new java.util.HashSet<>();
    private final android.os.Handler chordHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final java.util.Map<Integer,PhysicalKeys> keyboards = new java.util.HashMap<>();

    private void clearChords() {
        for (PhysicalKeys k : keyboards.values()) k.cancel();
        keyboards.clear();
    }

    @Override public void onStartInput(EditorInfo info, boolean restarting) {
        if (!restarting) clearChords();
        super.onStartInput(info, restarting);
    }

    @Override public void onFinishInput() {
        clearChords();
        declined=false;
        super.onFinishInput();
    }

    @Override public void onDestroy() {
        clearChords();
        ((InputManager) getSystemService(INPUT_SERVICE)).unregisterInputDeviceListener(devices);
        preferences(this).unregisterOnSharedPreferenceChangeListener(changes);
        super.onDestroy();
    }

    /** Ctrl+Space switches language while typing on a physical keyboard. */
    @Override public boolean onKeyDown(int code, KeyEvent event) {
        if (code==KeyEvent.KEYCODE_BACK && bubble!=null && isInputViewShown()) {
            // Back closes the menu. Otherwise it belongs to the app, not to the bubble.
            closedMenu=bubble.closeMenu();
            return closedMenu;
        }
        showBubble(event);
        if (event.getScanCode() > 0 && event.getDeviceId() >= 0 && getCurrentInputConnection() != null) {
            android.view.InputDevice device = event.getDevice();
            if (device != null && config.excluded.contains(device.getName())) return super.onKeyDown(code,event);
            PhysicalKeys keys = keyboards.computeIfAbsent(event.getDeviceId(),
                    id -> new PhysicalKeys(this::getCurrentInputConnection, chordHandler, config, english, activeMap));
            keys.custom = custom;
            EditorInfo editor=getCurrentInputEditorInfo();
            keys.raw=editor==null || editor.inputType==android.text.InputType.TYPE_NULL;
            if (keys.down(event)) return true;
        }
        if (code == KeyEvent.KEYCODE_SPACE && event.hasModifiers(KeyEvent.META_CTRL_ON)
                && getCurrentInputEditorInfo() != null) {
            if (event.getRepeatCount() == 0 && toggleLanguage()) languageKeys.add(event.getDeviceId());
            if (languageKeys.contains(event.getDeviceId())) return true;
        }
        return super.onKeyDown(code, event);
    }

    @Override public boolean onKeyUp(int code, KeyEvent event) {
        if (code==KeyEvent.KEYCODE_BACK && closedMenu) { closedMenu=false; return true; }
        PhysicalKeys keys = keyboards.get(event.getDeviceId());
        if (keys != null && keys.up(event)) return true;
        if (code == KeyEvent.KEYCODE_SPACE && languageKeys.remove(event.getDeviceId())) return true;
        return super.onKeyUp(code, event);
    }
}
