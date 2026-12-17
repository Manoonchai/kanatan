package org.manoonchai.kanatan;
import java.nio.file.*;
class LayoutTest {
    static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    public static void main(String[] args) throws Exception {
        String english=Files.readString(Path.of("assets/colemak-dhm.kcm"));
        Kcm en=Kcm.parse(english), th=Kcm.parse(Files.readString(Path.of("assets/manoonchai.kcm")));
        for (String row:new String[]{"qwfpbjluy;","arstgmneio","zxcdvkh","ใตหลสปักิบ","งเรนมอา่้ว","ุไทยจคี","1234567890"}) {
            int start=row.startsWith("1")?2:row.length()==7?44:row.startsWith("q")||row.startsWith("ใ")?16:30;
            Kcm k=row.charAt(0)>127?th:en;
            for (int i=0;i<row.length();i++) check(k.text(start+i,"base").equals(row.substring(i,i+1)));
        }
        String positions="QWERTYUIOPASDFGHJKLZXCVBNM";
        for (char key:positions.toCharArray()) {
            int scan=Kanata.scans.get(String.valueOf(Character.toLowerCase(key)));
            check(String.valueOf(key).equals(th.key(scan)));
        }
        check("SEMICOLON".equals(th.key(39)));
        check("ห".equals(th.translate(18,false,false,true)));
        check("ษ".equals(th.translate(30,true,false,false)));
        check("๑".equals(th.translate(2,false,false,true)));
        check("x".equals(Kcm.parse(english.replace("base: 'a'","base: 'x'")).text(30,"base")));
        try { Kcm.parse(english+"\ninvalid"); throw new AssertionError(); } catch (IllegalArgumentException expected) {}
        System.out.println("Layout tests passed");
    }
}
