package org.manoonchai.kanatan;

import android.content.SharedPreferences;
import android.inputmethodservice.InputMethodService;
import android.os.Build;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.view.inputmethod.InputMethodSubtype;

/** Hardware IME with a minimal escape hatch when the physical keyboard is absent. */
public class KeyboardService extends InputMethodService {
    private boolean isThai;
    private Kanata config;
    private Kcm english,thaiLayout;
    private void loadConfig() {
        clearChords();
        config=preferences(this).getBoolean("chords",true)?Kanata.parse(Config.source(this)):new Kanata();
        english=Kcm.parse(Config.source(this,Config.EN));
        thaiLayout=Kcm.parse(Config.source(this,Config.TH));
    }
    private final SharedPreferences.OnSharedPreferenceChangeListener changes = (p,key) -> {
        if (Config.KEY.equals(key) || Config.EN.equals(key) || Config.TH.equals(key) || "chords".equals(key)) {
            loadConfig();
        }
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
        loadConfig();
        preferences(this).registerOnSharedPreferenceChangeListener(changes);
        enableLanguages(this);
        InputMethodSubtype current = manager().getCurrentInputMethodSubtype();
        isThai = current != null && thai(current);
    }

    @Override public View onCreateInputView() {
        return shortcuts(this, () -> startActivity(new android.content.Intent(this, Setup.class)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK | android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP)),
            () -> manager().showInputMethodPicker());
    }

    static android.widget.LinearLayout shortcuts(android.content.Context context, Runnable setup, Runnable picker) {
        android.widget.LinearLayout row = new android.widget.LinearLayout(context);
        int pad = (int)(8 * context.getResources().getDisplayMetrics().density);
        row.setPadding(pad,pad,pad,pad);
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
        clearChords();
        isThai = subtype != null && thai(subtype);
    }

    private InputMethodManager manager() { return (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE); }

    private static boolean thai(InputMethodSubtype subtype) { return subtype.getLanguageTag().startsWith("th")
        || subtype.getLocale().startsWith("th"); }

    static int nextIndex(int size, int current) {
        return size == 0 ? -1 : (current + 1) % size;
    }

    private boolean toggleLanguage() {
        InputMethodManager im = manager();
        for (InputMethodInfo info : im.getEnabledInputMethodList()) {
            if (!info.getPackageName().equals(getPackageName())) continue;
            java.util.List<InputMethodSubtype> enabled = im.getEnabledInputMethodSubtypeList(info, true);
            int current = enabled.indexOf(im.getCurrentInputMethodSubtype());
            int next = nextIndex(enabled.size(), current);
            if (next < 0 || next == current) return false;
            InputMethodSubtype target = enabled.get(next);
            if (Build.VERSION.SDK_INT >= 28) switchInputMethod(info.getId(), target);
            else im.setInputMethodAndSubtype(getWindow().getWindow().getAttributes().token, info.getId(), target);
            return true;
        }
        return false;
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
        super.onFinishInput();
    }

    @Override public void onDestroy() {
        clearChords();
        preferences(this).unregisterOnSharedPreferenceChangeListener(changes);
        super.onDestroy();
    }

    /** Ctrl+Space switches language while typing on a physical keyboard. */
    @Override public boolean onKeyDown(int code, KeyEvent event) {
        if (event.getScanCode() > 0 && event.getDeviceId() >= 0 && getCurrentInputConnection() != null) {
            android.view.InputDevice device = event.getDevice();
            if (device != null && config.excluded.contains(device.getName())) return super.onKeyDown(code,event);
            PhysicalKeys keys = keyboards.computeIfAbsent(event.getDeviceId(),
                    id -> new PhysicalKeys(this::getCurrentInputConnection, chordHandler, config, english, thaiLayout));
            keys.thai = isThai;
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
        PhysicalKeys keys = keyboards.get(event.getDeviceId());
        if (keys != null && keys.up(event)) return true;
        if (code == KeyEvent.KEYCODE_SPACE && languageKeys.remove(event.getDeviceId())) return true;
        return super.onKeyUp(code, event);
    }
}
