package org.manoonchai.kanatan;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

public class Setup extends Activity {
    private LinearLayout content;
    private TextView status;
    private LinearLayout languages;

    private void showLanguages(InputMethodInfo info) {
        languages.removeAllViews();
        if (info == null || android.os.Build.VERSION.SDK_INT < 34) return;
        java.util.List<android.view.inputmethod.InputMethodSubtype> enabled =
            manager().getEnabledInputMethodSubtypeList(info, true);
        for (int i = 0; i < info.getSubtypeCount(); i++) {
            android.view.inputmethod.InputMethodSubtype subtype = info.getSubtypeAt(i);
            Switch row = new Switch(this);
            row.setText(subtype.getDisplayName(this, getPackageName(), getApplicationInfo()));
            row.setTextSize(17);
            row.setMinimumHeight((int)(48 * getResources().getDisplayMetrics().density));
            row.setChecked(enabled.contains(subtype));
            row.setOnClickListener(v -> {
                java.util.List<android.view.inputmethod.InputMethodSubtype> selected =
                    new java.util.ArrayList<>(manager().getEnabledInputMethodSubtypeList(info, true));
                if (row.isChecked()) {
                    if (!selected.contains(subtype)) selected.add(subtype);
                } else selected.remove(subtype);
                if (selected.isEmpty()) {
                    row.setChecked(true);
                    android.widget.Toast.makeText(this,"Keep at least one layout enabled",0).show();
                    return;
                }
                int[] ids = new int[selected.size()];
                for (int j=0; j<ids.length; j++) ids[j] = selected.get(j).hashCode();
                manager().setExplicitlyEnabledInputMethodSubtypes(info.getId(),ids);
                languages.postDelayed(this::refresh,250);
            });
            languages.addView(row);
        }
    }

    private TextView line(String text, int size) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setPadding(0, 16, 0, 16);
        content.addView(view);
        return view;
    }

    private void button(String text, Runnable action) {
        Button view = new Button(this);
        view.setText(text);
        view.setAllCaps(false);
        view.setOnClickListener(v -> action.run());
        content.addView(view);
    }

    private void option(String text, String key) {
        Switch view = new Switch(this);
        view.setText(text);
        view.setTextSize(16);
        view.setPadding(0, 16, 0, 16);
        view.setChecked(KeyboardService.preferences(this).getBoolean(key, true));
        view.setOnCheckedChangeListener((v, on) ->
            KeyboardService.preferences(this).edit().putBoolean(key, on).apply());
        content.addView(view);
    }

    private void open(String action) {
        try { startActivity(new Intent(action)); }
        catch (ActivityNotFoundException e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
    }

    private InputMethodManager manager() { return (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE); }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int p = (int) (20 * getResources().getDisplayMetrics().density);
        content.setPadding(p, p, p, p);
        scroll.addView(content);
        setContentView(scroll);
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            boolean night = (getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES;
            int light = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS;
            getWindow().getInsetsController().setSystemBarsAppearance(night ? 0 : light, light);
        }
        status = line("", 16);
        button("1. Turn on Kanatan", () -> open(Settings.ACTION_INPUT_METHOD_SETTINGS));
        button("2. Choose Kanatan", () -> manager().showInputMethodPicker());
        line("Physical keyboard layouts",20);
        languages = new LinearLayout(this);
        languages.setOrientation(LinearLayout.VERTICAL);
        content.addView(languages);
        if (android.os.Build.VERSION.SDK_INT < 34) button("Choose languages", () -> startActivity(
            new Intent(Settings.ACTION_INPUT_METHOD_SUBTYPE_SETTINGS).putExtra(Settings.EXTRA_INPUT_METHOD_ID,
                new android.content.ComponentName(this, KeyboardService.class).flattenToShortString())));
        line("Use US QWERTY in Android for both languages. Kanatan translates the physical keys. Ctrl+Space switches language.", 15);
        button("Physical keyboard settings", () -> open(Settings.ACTION_HARD_KEYBOARD_SETTINGS));
        option("Kanata physical keymaps", "chords");
        for (String name:new String[]{Config.KEY,Config.EN,Config.TH})
            button("Edit or import "+name, () -> startActivity(new Intent(this,Config.class).putExtra("file",name)));
        line("Default config: Pause briefly, then hold S and D together. Use physical H J K L for ← ↓ ↑ →, F for Backspace or ; for Delete. Release either key to exit.", 15);
        EditText field = new EditText(this);
        field.setHint("Type here to test");
        field.setSaveEnabled(false);
        field.setTextSize(20);
        field.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
            | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        content.addView(field);
        line("Defaults: Hold A + S + D for Alt navigation. Add F for Alt + Backspace. Hold S + D with C, V, Z or B for Ctrl shortcuts, I or O for tab navigation.", 15);
        line("Defaults: Tap left or right Shift for ( or ), left Win for minus, left Alt for underscore, Caps for Esc. Hold for Shift, Alt, Super or Super respectively.", 15);
        line("Without a physical keyboard, tap Switch keyboard to choose SwiftKey or another enabled keyboard.", 15);
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (!focused) return;
        KeyboardService.enableLanguages(this);
        refresh();
        languages.postDelayed(this::refresh,300);
    }

    private void refresh() {
        InputMethodInfo ours = null;
        for (InputMethodInfo info : manager().getEnabledInputMethodList())
            if (info.getPackageName().equals(getPackageName())) ours = info;
        showLanguages(ours);
        String current = Settings.Secure.getString(getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
        boolean selected = ours != null && ours.getId().equals(current);
        status.setText(ours == null ? "Not turned on yet" : !selected ? "Turned on, not selected"
            : "Ready • " + manager().getEnabledInputMethodSubtypeList(ours,true).size() + " enabled");
    }
}
