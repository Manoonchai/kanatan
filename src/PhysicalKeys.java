package org.manoonchai.kanatan;

import android.os.Handler;
import android.view.KeyEvent;
import android.view.inputmethod.InputConnection;
import java.util.*;
import static android.view.KeyEvent.*;

final class PhysicalKeys implements Chord.Output<KeyEvent> {
    private final java.util.function.Supplier<InputConnection> connection;
    private final Handler handler;
    private final Chord<KeyEvent> chord;
    private final Runnable timeout;
    private final Kanata config;
    boolean thai, raw;
    private final Kcm english, manoonchai;
    private final Map<Integer,String> typed = new HashMap<>();
    private final Map<Integer,KeyEvent> held = new HashMap<>(), taps = new HashMap<>();
    private final Map<Integer,Kanata.Bind> modifiers = new HashMap<>();
    private final Set<Integer> used = new HashSet<>();
    private KeyEvent extra;
    PhysicalKeys(java.util.function.Supplier<InputConnection> connection, Handler handler,Kanata config,Kcm english,Kcm manoonchai) {
        this.english=english;
        this.manoonchai=manoonchai;
        this.connection=connection;
        this.handler=handler;
        this.config=config;
        chord=new Chord<>(this,config);
        timeout=chord::flush;
    }
    public void schedule(long at) {
        handler.removeCallbacks(timeout);
        handler.postAtTime(timeout, at);
    }
    private void send(KeyEvent event) {
        InputConnection ic = connection.get();
        if (ic != null) ic.sendKeyEvent(event);
    }
    void cancel() { handler.removeCallbacks(timeout); }

    // Shortcuts follow the English layout even in Thai mode.
    private int code(String key) {
        String label=english.key(Kanata.scans.get(key));
        if (label!=null) {
            int value=keyCodeFromString("KEYCODE_"+label);
            if (value!=KEYCODE_UNKNOWN) return value;
        }
        switch (key) {
            case "grv": return KEYCODE_GRAVE;
            case "esc": return KEYCODE_ESCAPE;
            case "bspc": return KEYCODE_DEL;
            case "del": return KEYCODE_FORWARD_DEL;
            case "ret": return KEYCODE_ENTER;
            case "spc": return KEYCODE_SPACE;
            case "caps": return KEYCODE_CAPS_LOCK;
            case "pgup": return KEYCODE_PAGE_UP;
            case "pgdn": return KEYCODE_PAGE_DOWN;
            case "home": return KEYCODE_MOVE_HOME;
            case "end": return KEYCODE_MOVE_END;
            case "ins": return KEYCODE_INSERT;
            case "up": return KEYCODE_DPAD_UP;
            case "down": return KEYCODE_DPAD_DOWN;
            case "left": return KEYCODE_DPAD_LEFT;
            case "right": return KEYCODE_DPAD_RIGHT;
            case "-": return KEYCODE_MINUS;
            case "=": return KEYCODE_EQUALS;
            case "'": return KEYCODE_APOSTROPHE;
            case "[": return KEYCODE_LEFT_BRACKET;
            case "]": return KEYCODE_RIGHT_BRACKET;
            case "\\": return KEYCODE_BACKSLASH;
            case ",": return KEYCODE_COMMA;
            case ".": return KEYCODE_PERIOD;
            case "/": return KEYCODE_SLASH;
            default: return keyCodeFromString("KEYCODE_"+key.toUpperCase(Locale.ROOT));
        }
    }
    private int mods(KeyEvent e) {
        int m=e.getMetaState();
        for (int scan:modifiers.keySet()) {
            switch(scan) {
                case 58: m &= ~(META_CAPS_LOCK_ON|META_ALT_RIGHT_ON|META_ALT_ON); break;
                case 56: case 100: m &= ~META_ALT_MASK; break;
                case 125: case 126: m &= ~META_META_MASK; break;
                case 42: case 54: m &= ~META_SHIFT_MASK; break;
                case 29: case 97: m &= ~META_CTRL_MASK; break;
            }
        }
        for (Kanata.Bind b:modifiers.values()) {
            switch(b.key) {
                case "lsft": m|=META_SHIFT_LEFT_ON; break;
                case "rsft": m|=META_SHIFT_RIGHT_ON; break;
                case "lmet": m|=META_META_LEFT_ON; break;
                case "rmet": m|=META_META_RIGHT_ON; break;
                case "lalt": m|=META_ALT_LEFT_ON; break;
                case "ralt": m|=META_ALT_RIGHT_ON; break;
                case "lctl": m|=META_CTRL_LEFT_ON; break;
                case "rctl": m|=META_CTRL_RIGHT_ON; break;
            }
        }
        if (chord.active() && chord.current.alt) m|=META_ALT_LEFT_ON;
        if (config.base.containsKey(58)) m &= ~META_CAPS_LOCK_ON;
        return normalizeMetaState(m);
    }
    private KeyEvent mapped(KeyEvent e,int key,int meta) {
        return new KeyEvent(e.getDownTime(),e.getEventTime(),ACTION_DOWN,key,e.getRepeatCount(),
            meta,e.getDeviceId(),e.getScanCode(),FLAG_SOFT_KEYBOARD|FLAG_KEEP_TOUCH_MODE,e.getSource());
    }
    private KeyEvent action(KeyEvent e,String name,int meta) {
        while (name.length()>2 && name.charAt(1)=='-') {
            switch(name.charAt(0)) {
                case 'C': meta|=META_CTRL_ON; break;
                case 'S': meta|=META_SHIFT_ON; break;
                case 'A': meta|=META_ALT_ON; break;
                case 'M': meta|=META_META_ON; break;
            }
            name=name.substring(2);
        }
        return mapped(e,code(name),meta);
    }
    @Override public void activate(Kanata.Rule rule,KeyEvent e) {
        if (rule.extra!=null) {
            extra=action(e,rule.extra,mods(e));
            send(extra);
        }
    }
    @Override public void releaseChord() {
        if (extra!=null) send(KeyEvent.changeAction(extra,ACTION_UP));
        extra=null;
    }
    @Override public void type(KeyEvent e) { dispatch(e,true); }

    boolean down(KeyEvent e) {
        int scan=e.getScanCode();
        used.addAll(taps.keySet());
        if (extra!=null && chord.current.keys.contains(scan) && e.getRepeatCount()>0) {
            send(KeyEvent.changeTimeRepeat(extra,e.getEventTime(),e.getRepeatCount()));
            return true;
        }
        if (chord.down(scan,e.getEventTime(),e.getRepeatCount()>0,(mods(e)&(META_ALT_MASK|META_SHIFT_MASK|META_META_MASK|META_CTRL_MASK))==0 && taps.isEmpty(),
                KeyEvent.isModifierKey(e.getKeyCode()),config.triggers.contains(scan)?new KeyEvent(e):null)) return true;
        return dispatch(e,false);
    }
    private boolean text(int input,int scan,int meta) {
        if (raw || (meta & (META_CTRL_MASK | META_META_MASK | META_ALT_LEFT_ON))!=0) return false;
        boolean altGr=(meta & META_ALT_RIGHT_ON)!=0;
        if (!altGr && (meta & META_ALT_ON)!=0) return false;
        String value=(thai?manoonchai:english).translate(scan,(meta&META_SHIFT_ON)!=0,
            (meta&META_CAPS_LOCK_ON)!=0,altGr);
        InputConnection ic=connection.get();
        if (value==null || ic==null || !ic.commitText(value,1)) return false;
        typed.put(input,value);
        return true;
    }

    private boolean dispatch(KeyEvent e,boolean replay) {
        int scan=e.getScanCode();
        if (typed.containsKey(scan)) {
            InputConnection ic=connection.get();
            if (ic!=null) ic.commitText(typed.get(scan),1);
            return true;
        }
        if (modifiers.containsKey(scan)) return true;
        KeyEvent previous=held.get(scan);
        if (previous!=null) {
            send(KeyEvent.changeTimeRepeat(previous,e.getEventTime(),e.getRepeatCount()));
            return true;
        }
        Kanata.Bind b=chord.active()?config.layers.get(chord.current.layer).get(scan):null;
        if (b==null) b=config.base.get(scan);
        int m=mods(e);
        if (b!=null && Kanata.modifier(b.key)) {
            modifiers.put(scan,b);
            if (b.tap!=null) taps.put(scan,new KeyEvent(e));
            return true;
        }
        String name=b==null?null:b.key;
        if (b==null && !thai && (m & (META_CTRL_MASK|META_ALT_MASK|META_META_MASK))==0) {
            name=config.overrides.get(scan+((m&META_SHIFT_ON)!=0?1000:0));
            if (name!=null) m &= ~META_SHIFT_MASK;
        }
        int target=scan;
        KeyEvent result;
        if (name!=null) {
            result=action(e,name,m);
            target=Kanata.scans.get(name.replaceFirst("^(?:[CSAM]-)+",""));
            m=result.getMetaState();
        } else {
            int key=e.getKeyCode();
            String label=english.key(scan);
            if (label!=null) {
                int mappedCode=keyCodeFromString("KEYCODE_"+label);
                if (mappedCode!=KEYCODE_UNKNOWN) key=mappedCode;
            }
            result=mapped(e,key,m);
        }
        if (text(scan,target,m)) return true;
        if (!replay && name==null && result.getKeyCode()==e.getKeyCode() && m==e.getMetaState()) return false;
        held.put(scan,result);
        send(result);
        return true;
    }
    boolean up(KeyEvent e) {
        int scan=e.getScanCode();
        if (chord.up(scan)) return true;
        if (typed.remove(scan)!=null) return true;
        Kanata.Bind b=modifiers.remove(scan);
        if (b!=null) {
            KeyEvent tap=taps.remove(scan);
            boolean alone=!used.remove(scan);
            if (tap!=null && alone && !e.isCanceled() && e.getEventTime()-tap.getEventTime()<b.timeout) {
                KeyEvent out=action(e,b.tap,0);
                send(out); send(KeyEvent.changeAction(out,ACTION_UP));
            }
            return true;
        }
        KeyEvent old=held.remove(scan);
        if (old==null) return false;
        send(KeyEvent.changeAction(KeyEvent.changeTimeRepeat(old,e.getEventTime(),0),ACTION_UP));
        return true;
    }
}
