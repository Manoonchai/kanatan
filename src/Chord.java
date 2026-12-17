package org.manoonchai.kanatan;

import java.util.*;

/** Pending physical keys are replayed in insertion order if no chord matches. */
final class Chord<T> {
    private final Kanata config;
    Kanata.Rule current;
    interface Output<T> {
        void type(T original);
        void schedule(long at);
        void activate(Kanata.Rule rule, T original);
        void releaseChord();
    }
    private final Output<T> output;
    private final Set<Integer> swallowed = new HashSet<>();
    private final Map<Integer,T> pending = new LinkedHashMap<>();
    private final Set<Integer> participants = new HashSet<>();
    private long last = -10000, deadline;
    Chord(Output<T> output, Kanata config) { this.output = output; this.config=config; }
    boolean active() { return !participants.isEmpty(); }

    void flush() {
        if (pending.isEmpty()) return;
        for (Kanata.Rule rule:config.rules) {
            if (pending.keySet().containsAll(rule.keys) && rule.keys.size()>participants.size()) {
                current=rule;
                participants.clear();
                participants.addAll(rule.keys);
            }
        }
        if (current!=null) {
            swallowed.addAll(participants);
            output.activate(current,pending.get(participants.iterator().next()));
        }
        for (Map.Entry<Integer,T> entry : pending.entrySet())
            if (!participants.contains(entry.getKey())) output.type(entry.getValue());
        pending.clear();
    }

    boolean down(int scan, long time, boolean repeat, boolean eligible, boolean modifier, T event) {
        boolean idle = time - last >= config.idle;
        if (!modifier) last = time;
        if (!pending.isEmpty() && time > deadline) flush();
        if (swallowed.contains(scan)) return true;
        if (eligible && !repeat && !active() && config.triggers.contains(scan)
                && (idle || !pending.isEmpty()) && !pending.containsKey(scan)) {
            if (pending.isEmpty()) {
                deadline = time + config.window;
                output.schedule(deadline + 1);
            }
            pending.put(scan,event);
            boolean longer=false;
            for (Kanata.Rule r:config.rules)
                if (r.keys.size()>pending.size() && r.keys.containsAll(pending.keySet())) longer=true;
            if (!longer) flush();
            return true;
        }
        flush();
        return false;
    }

    boolean up(int scan) {
        if (!pending.isEmpty()) flush();
        if (participants.contains(scan)) {
            output.releaseChord();
            current=null;
            participants.clear();
        }
        return swallowed.remove(scan);
    }
}
