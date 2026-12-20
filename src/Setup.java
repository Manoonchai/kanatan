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

    private Layouts layouts;
    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener updates=(prefs,key)->{
        if (Layouts.REVISION.equals(key)) refresh();
    };
    @Override protected void onStart() {
        super.onStart();
        KeyboardService.preferences(this).registerOnSharedPreferenceChangeListener(updates);
    }
    @Override protected void onStop() {
        KeyboardService.preferences(this).unregisterOnSharedPreferenceChangeListener(updates);
        super.onStop();
    }
    private void message(String s) { android.widget.Toast.makeText(this,s,android.widget.Toast.LENGTH_LONG).show(); }

    private void edit(String name) {
        startActivity(new Intent(this,Config.class).putExtra("file",name));
    }
    private void showLanguages() {
        languages.removeAllViews();
        String active=layouts.active();
        for (String name:layouts.names()) {
            LinearLayout row=new LinearLayout(this);
            Switch toggle=new Switch(this);
            toggle.setText(name+(name.equals(active)?"  •  Active":""));
            toggle.setChecked(layouts.enabled(name));
            toggle.setOnClickListener(v -> {
                try { layouts.change(name,toggle.isChecked(),false); }
                catch (IllegalArgumentException e) { message(e.getMessage()); }
                refresh();
            });
            row.addView(toggle,new LinearLayout.LayoutParams(0,-2,1));
            Button menu=new Button(this);
            menu.setText("Manage");
            menu.setAllCaps(false);
            menu.setContentDescription("Manage "+name);
            menu.setOnClickListener(v -> new android.app.AlertDialog.Builder(this)
                .setTitle(name).setItems(new String[]{"Use now","Edit or export","Duplicate","Remove"},(d,i)->{
                    if (i==0) { layouts.select(name); refresh(); }
                    if (i==1) edit(name);
                    if (i==2) add(name.substring(0,name.length()-4)+" copy.kcm",layouts.read(name));
                    if (i==3) new android.app.AlertDialog.Builder(this)
                        .setTitle("Remove "+name+"?")
                        .setMessage("This deletes the local file and its edits. Export it first to keep a copy.")
                        .setNegativeButton("Cancel",null).setPositiveButton("Remove",(dialog,which)->{
                            try { layouts.change(name,false,true); }
                            catch (IllegalArgumentException e) { message(e.getMessage()); }
                            refresh();
                        }).show();
                }).show());
            row.addView(menu);
            languages.addView(row);
        }
    }
    private void add(String initial,String text) {
        EditText input=new EditText(this);
        input.setSingleLine();
        input.setText(initial);
        input.selectAll();
        android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(this)
            .setTitle("Name the new layout").setView(input)
            .setNegativeButton("Cancel",null).setPositiveButton("Add",null).show();
        dialog.getButton(-1).setOnClickListener(v->{
            try {
                String name=Layouts.normalize(input.getText().toString());
                layouts.add(name,text);
                dialog.dismiss();
                refresh();
                edit(name);
            } catch (IllegalArgumentException e) { input.setError(e.getMessage()); }
        });
    }
    private void addLayout() {
        new android.app.AlertDialog.Builder(this).setTitle("Add layout")
            .setItems(new String[]{"Import .kcm file","Start from ColemakDHm","Start from Manoonchai"},(d,i)->{
                if (i==0) startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),10);
                else {
                    String name=i==1?Config.EN:Config.TH;
                    add(layouts.names().contains(name)?"new-layout.kcm":name,Config.bundled(this,name));
                }
            }).show();
    }

    @Override protected void onActivityResult(int code,int result,Intent data) {
        super.onActivityResult(code,result,data);
        if (code!=10 || result!=RESULT_OK || data==null || data.getData()==null) return;
        android.net.Uri uri=data.getData();
        try {
            String name="imported.kcm";
            String column=android.provider.OpenableColumns.DISPLAY_NAME;
            try (android.database.Cursor c=getContentResolver().query(uri,new String[]{column},null,null,null)) {
                if (c!=null && c.moveToFirst() && !c.isNull(0)) name=c.getString(0);
            }
            String text=Config.read(getContentResolver().openInputStream(uri));
            Kcm.parse(text);
            add(name,text);
        } catch (java.io.IOException | RuntimeException e) { message("Import failed • "+e.getMessage()); }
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
        layouts=new Layouts(this);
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
        button("+ Add layout", this::addLayout);
        line("Use US QWERTY in Android for both languages. Kanatan translates the physical keys. Ctrl+Space switches language.", 15);
        button("Physical keyboard settings", () -> open(Settings.ACTION_HARD_KEYBOARD_SETTINGS));
        option("Kanata physical keymaps", "chords");
        option("Floating bubble with a physical keyboard", Bubble.ENABLED);
        button("Edit or import kanata.kbd", () -> edit(Config.KEY));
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

    }

    private void refresh() {
        InputMethodInfo ours = null;
        for (InputMethodInfo info : manager().getEnabledInputMethodList())
            if (info.getPackageName().equals(getPackageName())) ours = info;
        showLanguages();
        String current = Settings.Secure.getString(getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
        boolean selected = ours != null && ours.getId().equals(current);
        status.setText(ours == null ? "Not turned on yet" : !selected ? "Turned on, not selected"
            : "Ready • " + layouts.enabled().size() + " enabled");
    }
}
