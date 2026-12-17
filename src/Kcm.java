package org.manoonchai.kanatan;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads the characters of an Android .kcm overlay, with US defaults for keys it leaves out. */
public final class Kcm {
    private static final Pattern MAP = Pattern.compile("^\\s*map\\s+key\\s+(\\d+)\\s+(\\w+)", Pattern.MULTILINE);
    private static final Pattern KEY = Pattern.compile("key\\s+(\\w+)\\s*\\{");
    private static final Pattern LINE = Pattern.compile("^\\s*([\\w+, ]+?)\\s*:\\s*'(\\\\u[0-9a-fA-F]{4}|\\\\.|[^'\\\\])'", Pattern.MULTILINE);
    private static final String[][] US = {
        {"0", "0", ")"}, {"1", "1", "!"}, {"2", "2", "@"}, {"3", "3", "#"}, {"4", "4", "$"},
        {"5", "5", "%"}, {"6", "6", "^"}, {"7", "7", "&"}, {"8", "8", "*"}, {"9", "9", "("},
        {"GRAVE", "`", "~"}, {"MINUS", "-", "_"}, {"EQUALS", "=", "+"}, {"LEFT_BRACKET", "[", "{"},
        {"RIGHT_BRACKET", "]", "}"}, {"BACKSLASH", "\\", "|"}, {"SEMICOLON", ";", ":"},
        {"APOSTROPHE", "'", "\""}, {"COMMA", ",", "<"}, {"PERIOD", ".", ">"}, {"SLASH", "/", "?"}};
    private static final int[] US_SCANS = {11, 2, 3, 4, 5, 6, 7, 8, 9, 10, 41, 12, 13, 26, 27, 43, 39, 40, 51, 52, 53};

    private final Map<Integer, String> keys = new HashMap<>();
    private final Map<String, String> characters = new HashMap<>();

    public static Kcm parse(String source) {
        Kcm out = new Kcm();
        for (int i = 0; i < US.length; i++) {
            out.keys.put(US_SCANS[i], US[i][0]);
            out.characters.put(US[i][0] + "/base", US[i][1]);
            out.characters.put(US[i][0] + "/shift", US[i][2]);
        }
        String block=null;
        int line=0;
        boolean overlay=false;
        java.util.Set<Integer> scans=new java.util.HashSet<>();
        java.util.Set<String> fields=new java.util.HashSet<>();
        for (String raw:source.split("\n")) {
            line++;
            String t=raw.trim();
            if (t.isEmpty() || t.startsWith("#")) continue;
            if (block==null) {
                if (t.equals("type OVERLAY") && !overlay) { overlay=true; continue; }
                Matcher map=MAP.matcher(t), key=KEY.matcher(t);
                if (map.matches()) {
                    int scan=Integer.parseInt(map.group(1));
                    if (!scans.add(scan)) throw new IllegalArgumentException("Duplicate scan at line "+line);
                    out.keys.put(scan,map.group(2));
                    continue;
                }
                if (key.matches()) { block=key.group(1); continue; }
            } else {
                if (t.equals("}")) { block=null; continue; }
                Matcher field=LINE.matcher(t);
                if (field.matches()) {
                    for (String mod:field.group(1).split(",")) {
                        String m=mod.trim().replace("shift+ralt","ralt+shift");
                        if (!m.matches("label|base|shift|capslock|capslock\\+shift|ralt|ralt\\+shift") ||
                                !fields.add(block+"/"+m))
                            throw new IllegalArgumentException("Invalid or duplicate modifier at line "+line);
                        out.characters.put(block+"/"+m,unescape(field.group(2)));
                    }
                    continue;
                }
            }
            throw new IllegalArgumentException("Unsupported KCM syntax at line "+line);
        }
        if (!overlay || block!=null) throw new IllegalArgumentException("Expected type OVERLAY and closed key blocks");
        for (int scan:US_SCANS) out.require(scan);
        for (int start:new int[]{16,30,44})
            for (int i=0;i<(start==44?7:10);i++) out.require(start+i);
        return out;
    }

    private void require(int scan) {
        if (text(scan,"base")==null || text(scan,"shift")==null)
            throw new IllegalArgumentException("Missing base or shift for scan "+scan);
    }

    String key(int scan) { return keys.get(scan); }

    String translate(int scan,boolean shift,boolean caps,boolean altGr) {
        String s=null;
        if (altGr) s=text(scan,shift?"ralt+shift":"ralt");
        if (s==null && caps) s=text(scan,shift?"capslock+shift":"capslock");
        return s!=null?s:text(scan,shift?"shift":"base");
    }

    private static String unescape(String text) {
        if (text.startsWith("\\u")) return String.valueOf((char) Integer.parseInt(text.substring(2), 16));
        return text.startsWith("\\") ? text.substring(1) : text;
    }

    /** Text for a Linux scan code and modifier, or null. */
    public String text(int scan, String modifier) {
        return characters.get(keys.get(scan) + "/" + modifier);
    }
}
