package org.manoonchai.kanatan;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.widget.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

public final class Config extends Activity {
    private static final int LIMIT=128*1024;
    static final String KEY="kanata.kbd";
    static final String EN="colemak-dhm.kcm", TH="manoonchai.kcm";
    private Layouts layouts;
    private String file;
    private EditText editor;
    private TextView status;

    static String read(InputStream input) throws IOException {
        if (input==null) throw new IOException("Cannot open file");
        try (InputStream in=input) {
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            byte[] block=new byte[4096];
            int n;
            while ((n=in.read(block))!=-1) {
                if (out.size()+n>LIMIT) throw new IOException("Maximum config size is 128 KiB");
                out.write(block,0,n);
            }
            return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(out.toByteArray())).toString()
                .replaceFirst("^\uFEFF","");
        }
    }
    static String bundled(Context context) {
        return bundled(context,KEY);
    }
    static String bundled(Context context,String name) {
        try { return read(context.getAssets().open(name)); }
        catch (IOException e) { throw new IllegalStateException(e); }
    }
    static String source(Context context) {
        return source(context,KEY);
    }
    static String source(Context context,String name) {
        String saved=KeyboardService.preferences(context).getString(name,null);
        // Applying the previous default in the editor saved a copy as a preference.
        // Only that exact copy should follow the new bundled layout.
        if (TH.equals(name) && saved!=null && legacyThaiDefault(saved)) return bundled(context,name);
        return saved==null?bundled(context,name):saved;
    }
    private static boolean legacyThaiDefault(String text) {
        try {
            byte[] digest=java.security.MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return new java.math.BigInteger(1,digest).toString(16).equals(
                "ffe7a612aeff498bdb9001794c3a46e28d86b4d01317a680d82678411e973dd0");
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }
    static Kanata apply(Context context,String text) {
        if (text.getBytes(StandardCharsets.UTF_8).length>LIMIT)
            throw new IllegalArgumentException("Maximum config size is 128 KiB");
        Kanata parsed=Kanata.parse(text);
        KeyboardService.preferences(context).edit().putString(KEY,text).apply();
        return parsed;
    }
    private void button(LinearLayout row,String title,Runnable action) {
        Button b=new Button(this);
        b.setAllCaps(false);
        b.setText(title);
        b.setOnClickListener(v -> action.run());
        row.addView(b,new LinearLayout.LayoutParams(0,-2,1));
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        file=getIntent().getStringExtra("file");
        layouts=new Layouts(this);
        if (file==null) file=KEY;
        if (!KEY.equals(file) && !layouts.names().contains(file)) { finish(); return; }
        boolean bundled=KEY.equals(file) || Layouts.bundled(file);
        setTitle(file);
        LinearLayout page=new LinearLayout(this);
        page.setFitsSystemWindows(true);
        page.setOrientation(LinearLayout.VERTICAL);
        setContentView(page);
        LinearLayout bar=new LinearLayout(this);
        page.addView(bar);
        button(bar,"Import",() -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),1));
        button(bar,"Export",() -> startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain").putExtra(Intent.EXTRA_TITLE,file),2));
        button(bar,bundled?"Reset":"Revert",() -> new android.app.AlertDialog.Builder(this)
            .setMessage(bundled?"Load the bundled config into the editor? Apply to activate it.":"Discard draft and reload saved layout?")
            .setNegativeButton("Cancel",null).setPositiveButton("Load",(d,i)-> draft(bundled?bundled(this,file):layouts.read(file))).show());
        status=new TextView(this);
        status.setPadding(24,12,24,12);
        status.setText("Local config • Import or edit, then tap Apply. Switch to a touch keyboard to type.");
        page.addView(status);
        editor=new EditText(this);
        editor.setId(100);
        editor.setTypeface(Typeface.MONOSPACE);
        editor.setTextSize(14);
        editor.setInputType(android.text.InputType.TYPE_CLASS_TEXT |
            android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        editor.setHorizontallyScrolling(true);
        editor.setGravity(android.view.Gravity.TOP|android.view.Gravity.START);
        editor.setText(KEY.equals(file)?source(this):layouts.read(file));
        editor.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            public void onTextChanged(CharSequence s,int start,int before,int count) {
                status.setText("Unsaved draft • Apply to activate");
            }
            public void afterTextChanged(android.text.Editable s) {}
        });
        page.addView(editor,new LinearLayout.LayoutParams(-1,0,1));
        Button save=new Button(this);
        save.setText("Apply "+file);
        save.setOnClickListener(v -> {
            try {
                if (!KEY.equals(file)) {
                    String text=editor.getText().toString();
                    if (text.getBytes(StandardCharsets.UTF_8).length>LIMIT) throw new IllegalArgumentException("Maximum size is 128 KiB");
                    layouts.save(file,text);
                    status.setText("Applied • "+file);
                    return;
                }
                Kanata k=apply(this,editor.getText().toString());
                status.setText("Applied • "+k.rules.size()+" chords • "+k.layers.size()+(k.layers.size()==1?" layer • ":" layers • ")+k.base.size()+" base mappings");
            } catch (IllegalArgumentException ex) { status.setText("Not applied • "+ex.getMessage()); }
        });
        page.addView(save);
    }
    private void draft(String text) {
        editor.setText(text);
        editor.setSelection(0);
        status.setText("Draft loaded • Tap Apply to validate and activate");
    }
    @Override protected void onActivityResult(int code,int result,Intent data) {
        super.onActivityResult(code,result,data);
        if (result!=RESULT_OK || data==null || data.getData()==null) return;
        try {
            if (code==1) draft(read(getContentResolver().openInputStream(data.getData())));
            if (code==2) try (OutputStream out=getContentResolver().openOutputStream(data.getData(),"wt")) {
                if (out==null) throw new IOException("Cannot write file");
                out.write(editor.getText().toString().getBytes(StandardCharsets.UTF_8));
                status.setText("Draft exported");
            }
        } catch (IOException | RuntimeException e) { status.setText("File error • "+e.getMessage()); }
    }
}
