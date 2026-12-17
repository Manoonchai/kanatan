package org.manoonchai.kanatan;
import java.nio.file.*;
public class ConfigTest {
    static void check(boolean value) { if (!value) throw new AssertionError(); }
    static String source() throws Exception {return Files.readString(Path.of("assets/kanata.kbd"));}
    public static void main(String[] args) throws Exception {
        String s=source();
        Kanata k=Kanata.parse(s);
        check(k.rules.size()==3 && k.idle==200 && k.window==50 && k.base.get(56).tap.equals("S--"));
        check(k.overrides.get(25).equals("S-p") && k.layers.get("superduper").get(47).key.equals("C-b"));
        k=Kanata.parse(s.replace("h left","h home").replace("timeout 50","timeout 72"));
        check(k.window==72 && k.layers.get("superduper").get(35).key.equals("home"));
        for (String bad:new String[]{s+"(",s+"(include bad)",s.replace("h left","h wrong"),s.replace("@loption","@missing")}) {
            try { Kanata.parse(bad); throw new AssertionError(); } catch(IllegalArgumentException expected) {}
        }
        System.out.println("Config validation and edits passed");
    }
}
