package org.manoonchai.kanatan;

import java.util.*;
import java.util.regex.*;

/** Deliberately restricted, data-only Kanata reader. No includes or shell commands. */
final class Kanata {
    static final Map<String,Integer> scans = new HashMap<>();
    static void row(int start,String keys) {
        for (String key:keys.split(" ")) scans.put(key,start++);
    }
    static {
        row(1,"esc 1 2 3 4 5 6 7 8 9 0 - = bspc tab q w e r t y u i o p [ ] ret lctl a s d f g h j k l ; ' grv lsft \\ z x c v b n m , . / rsft kp* lalt spc caps f1 f2 f3 f4 f5 f6 f7 f8 f9 f10");
        row(87,"f11 f12 ro"); row(92,"henkan katakanahiragana muhenkan");
        row(96,"kprt rctl"); row(100,"ralt"); row(102,"home up pgup left right end down pgdn ins del");
        row(125,"lmet rmet"); scans.put("scln",39);
    }
    static final class Rule {
        final Set<Integer> keys = new LinkedHashSet<>();
        String layer, extra;
        boolean alt;
    }
    static final class Bind {
        String key, tap;
        int timeout;
        Bind(String key) { this.key=key; }
    }
    final Map<Integer,Bind> base = new HashMap<>();
    final Map<String,Map<Integer,Bind>> layers = new HashMap<>();
    final Map<Integer,String> overrides = new HashMap<>();
    final List<Rule> rules = new ArrayList<>();
    final Set<Integer> triggers = new HashSet<>();
    final Set<String> excluded = new HashSet<>();
    int idle=0, window=0;

    private static class Node extends ArrayList<Node> {
        String atom;
        int line;
        void require(boolean ok,String why) {
            if (!ok) throw new IllegalArgumentException("Line "+line+": "+why);
        }
        String text() { require(atom!=null,"Expected a name or key"); return atom; }
        int scan() {
            Integer i=scans.get(text());
            require(i!=null,"Unknown physical key "+atom);
            return i;
        }
    }
    private static Node read(String s) {
        Node root=new Node();
        Deque<Node> stack=new ArrayDeque<>();
        stack.push(root);
        int line=1;
        Matcher m=Pattern.compile(";;[^\\n]*|\\n|[() ]|\"[^\"\\n]*\"|[^\\s()\"]+|\"").matcher(s);
        while (m.find()) {
            String t=m.group();
            if (t.equals("\n")) { line++; continue; }
            if (t.equals(" ") || t.startsWith(";;")) continue;
            Node n=new Node(); n.line=line;
            if (t.equals(")")) {
                n.require(stack.size()>1,"Unexpected )"); stack.pop(); continue;
            }
            stack.peek().add(n);
            if (t.equals("(")) {
                n.require(stack.size()<32,"Too deeply nested"); stack.push(n);
            } else {
                n.require(!t.equals("\""),"Unclosed quote");
                n.atom=t.startsWith("\"") ? t.substring(1,t.length()-1) : t;
            }
        }
        stack.peek().require(stack.size()==1,"Missing )");
        return root;
    }
    private final Map<String,Node> aliases=new HashMap<>(), vars=new HashMap<>();
    private Node resolve(Node n) {
        for (int i=0;i<24;i++) {
            if (n.atom==null || !(n.atom.startsWith("@") || n.atom.startsWith("$"))) return n;
            Node next=(n.atom.startsWith("@")?aliases:vars).get(n.atom.substring(1));
            n.require(next!=null,"Undefined "+n.atom);
            n=next;
        }
        throw new IllegalArgumentException("Circular alias or variable");
    }
    private int number(Node n) {
        String s=resolve(n).text();
        n.require(s.matches("[0-9]{1,4}"),"Invalid milliseconds "+s);
        return Integer.parseInt(s);
    }
    static boolean modifier(String key) { return key.matches("[lr](sft|alt|met|ctl)"); }
    private String output(Node n) {
        String s=resolve(n).text();
        String key=s.replaceFirst("^(?:[CSAM]-)+","");
        n.require(scans.containsKey(key) && !key.matches("ro|henkan|muhenkan|katakanahiragana|kp.*")
            && (!modifier(key) || key.equals(s)),"Unsupported output "+s);
        return s;
    }
    private Bind bind(Node raw) {
        Node n=resolve(raw);
        if (n.atom!=null) return new Bind(output(n));
        n.require(n.size()==5 && n.get(0).text().equals("tap-hold-press"),"Expected tap-hold-press or key");
        Bind b=new Bind(output(n.get(4)));
        b.tap=output(n.get(3));
        b.timeout=number(n.get(2));
        n.require(modifier(b.key) && !modifier(b.tap) && number(n.get(1))==b.timeout,
            "Tap-hold needs equal timeouts and a modifier hold");
        return b;
    }
    private void config(Node name, Node value) {
        switch (name.text()) {
            case "chords-v2-min-idle": idle=number(value); break;
            case "linux-dev-names-exclude":
                value.require(value.atom==null,"Expected a device list");
                for (Node item:value) excluded.add(item.text()); break;
            case "process-unmapped-keys": value.require(value.text().equals("no"),"Only no supported"); break;
            case "concurrent-tap-hold": value.require(value.text().equals("yes"),"Only yes supported"); break;
            case "log-layer-changes": value.require(value.text().equals("no"),"Only no supported"); break;
            default: name.require(false,"Unsupported option "+name.atom);
        }
    }
    private void rule(Node keys,Node action,Node delay,Node end,Node disabled) {
        Rule r=new Rule();
        for (Node key:keys) key.require(r.keys.add(key.scan()),"Duplicate chord key");
        keys.require(r.keys.size()>=2,"Expected a chord");
        for (Rule prev:rules) keys.require(!r.keys.equals(prev.keys),"Duplicate chord");
        int ms=number(delay);
        delay.require(ms>0 && (window==0 || window==ms),"Use one positive chord timeout");
        window=ms;
        end.require(end.text().equals("first-release"),"Only first-release supported");
        Node a=resolve(action);
        a.require(a.size()>=2,"Expected layer-while-held or multi");
        Node layer=a;
        if (a.get(0).text().equals("multi")) {
            layer=a.get(1);
            for (int i=2;i<a.size();i++) {
                String key=output(a.get(i));
                if (key.equals("lalt")) r.alt=true;
                else {
                    a.require(!modifier(key) && r.extra==null,"Expected Alt and/or one key");
                    r.extra=key;
                }
            }
        }
        layer.require(layer.size()==2 && layer.get(0).text().equals("layer-while-held"),"Expected layer-while-held");
        r.layer=layer.get(1).text();
        disabled.require(disabled.atom==null && (disabled.isEmpty() || (disabled.size()==1 &&
            disabled.get(0).text().equals(r.layer))),"Only own-layer exclusions supported");
        triggers.addAll(r.keys); rules.add(r);
    }
    private static boolean shifted(Node n) {
        n.require(n.atom==null && (n.size()==1 || n.size()==2 && n.get(0).text().equals("lsft")),
            "Expected (key) or (lsft key)");
        return n.size()==2;
    }
    static Kanata parse(String text) {
        Kanata k=new Kanata();
        Node root=read(text);
        Node src=null, base=null;
        for (Node form:root) {
            form.require(!form.isEmpty(),"Expected a form");
            String op=form.get(0).text();
            if (op.equals("defsrc")) { form.require(src==null,"Duplicate defsrc"); src=form; }
            if (op.equals("defvar") || op.equals("defalias")) {
                form.require(form.size()%2==1,"Missing value");
                Map<String,Node> map=op.equals("defvar") ? k.vars:k.aliases;
                for(int i=1;i<form.size();i+=2) form.require(map.put(form.get(i).text(),form.get(i+1))==null,"Duplicate definition");
            }
        }
        if (src==null || src.size()<2) throw new IllegalArgumentException("Missing defsrc keys");
        for (Node form:root) {
            String op=form.get(0).text();
            switch(op) {
                case "defsrc": case "defvar": case "defalias": break;
                case "deflayer":
                    form.require(base==null && form.size()==src.size()+1 && form.get(1).text().equals("base"),
                        "Expected one base layer matching defsrc");
                    base=form;
                    Set<Integer> seen=new HashSet<>();
                    for(int i=1;i<src.size();i++) {
                        int scan=src.get(i).scan();
                        form.require(seen.add(scan),"Duplicate defsrc key");
                        Node n=form.get(i+1);
                        if (!"_".equals(n.atom)) k.base.put(scan,k.bind(n));
                    }
                    break;
                case "deflayermap":
                    form.require(form.size()>=2 && form.size()%2==0 && form.get(1).size()==1,"Invalid deflayermap");
                    Map<Integer,Bind> map=new HashMap<>();
                    form.require(k.layers.put(form.get(1).get(0).text(),map)==null,"Duplicate layer");
                    for(int i=2;i<form.size();i+=2) form.require(map.put(form.get(i).scan(),k.bind(form.get(i+1)))==null,"Duplicate layer key");
                    break;
                case "defchordsv2":
                    form.require(form.size()%5==1,"Incomplete chord");
                    for(int i=1;i<form.size();i+=5) k.rule(form.get(i),form.get(i+1),form.get(i+2),form.get(i+3),form.get(i+4));
                    break;
                case "defcfg": case "defoverrides":
                    form.require(form.size()%2==1,"Incomplete pair");
                    for(int i=1;i<form.size();i+=2) {
                        Node x=form.get(i), y=form.get(i+1);
                        if (op.equals("defcfg")) k.config(x,y);
                        else {
                            boolean from=shifted(x), to=shifted(y);
                            String target=k.output(y.get(y.size()-1));
                            y.require(!modifier(target),"Expected a printable key");
                            k.overrides.put(x.get(x.size()-1).scan()+(from?1000:0),(to?"S-":"")+target);
                        }
                    } break;
                default: form.require(false,"Unsupported "+op);
            }
        }
        for (Node alias:k.aliases.values()) k.bind(alias);
        if (base==null) throw new IllegalArgumentException("Missing deflayer base");
        for (Rule r:k.rules) if (!k.layers.containsKey(r.layer)) throw new IllegalArgumentException("Missing layer "+r.layer);
        return k;
    }
}
