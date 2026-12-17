package org.manoonchai.kanatan;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.AtomicFile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Each layout is an independent private file. Preferences only track selection and visibility. */
final class Layouts {
    static final String REVISION="layoutRevision";
    private final SharedPreferences prefs;
    private final File dir;
    private final Context context;

    Layouts(Context context) {
        this(context,context.getDir("layouts",0),KeyboardService.preferences(context));
    }

    Layouts(Context context,File dir,SharedPreferences prefs) {
        this.context=context;
        this.dir=dir;
        this.prefs=prefs;
        if (!prefs.getBoolean("layoutFiles",false)) {
            for (String name:new String[]{Config.EN,Config.TH}) {
                if (!file(name).exists()) write(name,Config.source(context,name));
            }
            prefs.edit().putBoolean("layoutFiles",true).remove(Config.EN).remove(Config.TH).apply();
        }
    }

    static boolean bundled(String name) { return Config.EN.equals(name) || Config.TH.equals(name); }

    static String normalize(String input) {
        String name=input.trim().replaceFirst("(?i)\\.kcm$","").trim();
        if (name.isEmpty() || name.startsWith(".") || name.matches("(?s).*[\\p{Cntrl}/\\\\].*")
                || name.getBytes(StandardCharsets.UTF_8).length>120)
            throw new IllegalArgumentException("Choose a short file name without path separators");
        return name+".kcm";
    }
    private File file(String name) {
        if (!normalize(name).equals(name)) throw new IllegalArgumentException("Invalid layout name");
        return new File(dir,name);
    }
    List<String> names() {
        String[] entries=dir.list((d,n)->n.endsWith(".kcm"));
        if (entries==null) throw new IllegalStateException("Cannot list layouts");
        List<String> list=new ArrayList<>(Arrays.asList(entries));
        list.sort(String.CASE_INSENSITIVE_ORDER);
        for (String name:new String[]{Config.TH,Config.EN}) if (list.remove(name)) list.add(0,name);
        return list;
    }
    String read(String name) {
        try { return Config.read(new AtomicFile(file(name)).openRead()); }
        catch (IOException e) { throw new IllegalArgumentException("Cannot read "+name,e); }
    }
    String shortcuts() {
        return file(Config.EN).exists()?read(Config.EN):Config.bundled(context,Config.EN);
    }
    private void write(String name,String text) {
        byte[] bytes=text.getBytes(StandardCharsets.UTF_8);
        if (bytes.length>128*1024) throw new IllegalArgumentException("Maximum size is 128 KiB");
        Kcm.parse(text);
        AtomicFile target=new AtomicFile(file(name));
        FileOutputStream out=null;
        try {
            out=target.startWrite();
            out.write(bytes);
            target.finishWrite(out);
        } catch (IOException e) {
            target.failWrite(out);
            throw new IllegalArgumentException("Could not write "+name,e);
        }
    }
    private void notifyChange(SharedPreferences.Editor edit) {
        edit.putLong(REVISION,prefs.getLong(REVISION,0)+1).apply();
    }
    void add(String name,String text) {
        for (String other:names()) if (name.equalsIgnoreCase(other))
            throw new IllegalArgumentException("Layout already exists. Choose a different name.");
        write(name,text);
        notifyChange(prefs.edit().remove("off:"+name).putString("activeFile",name));
    }
    void save(String name,String text) {
        if (!file(name).exists()) throw new IllegalArgumentException("Layout has been removed");
        write(name,text);
        notifyChange(prefs.edit());
    }
    boolean enabled(String name) { return !prefs.getBoolean("off:"+name,false); }
    List<String> enabled() {
        List<String> list=names();
        list.removeIf(name->!enabled(name));
        return list;
    }
    String active() {
        List<String> list=enabled();
        String saved=prefs.getString("activeFile",null);
        return list.contains(saved)?saved:list.get(0);
    }
    void select(String name) {
        if (!file(name).exists()) throw new IllegalArgumentException("Missing layout");
        notifyChange(prefs.edit().remove("off:"+name).putString("activeFile",name));
    }
    String cycle() {
        List<String> list=enabled();
        if (list.size()<2) return null;
        String next=list.get(KeyboardService.nextIndex(list.size(),list.indexOf(active())));
        select(next);
        return next;
    }
    void change(String name,boolean on,boolean remove) {
        List<String> rest=enabled();
        rest.remove(name);
        if ((!on || remove) && rest.isEmpty()) throw new IllegalArgumentException("Keep one layout enabled");
        SharedPreferences.Editor edit=prefs.edit();
        if ((!on || remove) && name.equals(active())) edit.putString("activeFile",rest.get(0));
        if (remove) {
            if (!file(name).delete()) throw new IllegalArgumentException("Could not remove "+name);
            edit.remove("off:"+name);
        } else edit.putBoolean("off:"+name,!on);
        notifyChange(edit);
    }
}
