package org.manoonchai.kanatan;

public class ChordTest implements Chord.Output<String> {
    String text = "";
    public void activate(Kanata.Rule rule,String e) {}
    public void releaseChord() {}
    long timer;
    Chord<String> c;
    public void type(String s) { text += s; }
    public void schedule(long when) { timer = when; }
    boolean press(int scan,long time) {
        return c.down(scan,time,false,true,false,scan == 31 ? "r" : "s");
    }
    static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    void run() throws Exception {
        c=new Chord<>(this,Kanata.parse(ConfigTest.source()));
        check(press(31,0) && timer == 51 && press(32,50));
        c.flush();
        check(text.isEmpty() && c.up(31) && !c.active());
        check(c.down(32,150,true,true,false,"s") && c.up(32));
        check(press(32,400) && press(31,420)); c.flush(); check(c.active() && c.up(31) && c.up(32));
        check(press(31,700) && !c.up(31) && text.equals("r"));
        check(!press(32,710)); // rapid normal typing
        check(press(32,1000) && !press(31,1051) && text.equals("rs"));
        check(press(31,1400) && !press(35,1401) && text.equals("rsr"));
        check(!c.down(31,1800,false,false,false,"ctrl-r"));
        check(press(31,2050));
        c.flush(); c.flush();
        check(text.equals("rsrr") && !c.active());
        System.out.println("Chord timing, ordering, cancellation and release checks passed");
    }
    public static void main(String[] args) throws Exception { new ChordTest().run(); }
}
