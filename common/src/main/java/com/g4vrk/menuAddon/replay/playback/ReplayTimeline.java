package com.g4vrk.menuAddon.replay.playback;

import com.g4vrk.menuAddon.replay.model.CombatClip;
import com.g4vrk.menuAddon.replay.model.CombatFrame;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Times are relative to the first captured frame. The cursor never skips a hit when seeking.
 */
public final class ReplayTimeline {

    private final List<CombatFrame> frames;
    private final long duration;
    private final int[] hits;
    private int index;
    private int hitIndex;
    private double time;
    private double speed;
    private boolean paused;

    public ReplayTimeline(
            final @NotNull CombatClip clip,
            final double speed
    ) {

        this.frames = clip.frames();
        this.duration = this.frames.get(this.frames.size() - 1).millis();
        this.speed = speed;
        this.hits = new int[(int) this.frames.stream().filter(CombatFrame::hit).count()];
        int n = 0;
        for (int i = 0; i < this.frames.size(); i++) {
            if (this.frames.get(i).hit()) {
                this.hits[n++] = i;
            }
        }
        seek(0);

    }

    public void seek(
            final long millis
    ) {

        this.index = 0;
        this.hitIndex = 0;
        this.time = Math.min(this.duration, Math.max(0, millis));
        advance(0);

    }

    public boolean advance(
            final long elapsed
    ) {

        final int previous = this.hitIndex;
        if (!this.paused) {
            this.time = Math.min(this.duration, this.time + elapsed * this.speed);
        }
        while (this.index + 1 < this.frames.size() && next().millis() <= this.time) {
            this.index++;
        }
        while (this.hitIndex < this.hits.length && this.hits[this.hitIndex] <= this.index) {
            this.hitIndex++;
        }
        return previous != this.hitIndex;

    }

    public void jump(
            final boolean forward
    ) {

        int i = this.hitIndex;
        if (!forward) {
            i--;
            if (i >= 0 && this.frames.get(this.hits[i]).millis() == (long) this.time) {
                i--;
            }
        }
        seek(i < 0 ? 0 : i >= this.hits.length ? this.duration : this.frames.get(this.hits[i]).millis());
        this.paused = true;

    }

    public void pause() {

        this.paused = !this.paused;

    }

    public void cycleSpeed() {

        this.speed = this.speed == 1 ? 0.5 : this.speed == 0.5 ? 0.25 : 1;

    }

    public @NotNull CombatFrame current() {

        return this.frames.get(this.index);

    }

    public @NotNull CombatFrame next() {

        return this.frames.get(Math.min(this.index + 1, this.frames.size() - 1));

    }

    public double fraction() {

        final long delta = next().millis() - current().millis();
        return delta <= 0 || delta > 250 ? 0 : (this.time - current().millis()) / delta;

    }

    public long millis() {

        return (long) this.time;

    }

    public long duration() {

        return this.duration;

    }

    public boolean paused() {

        return this.paused;

    }

    public int hitNumber() {

        return this.hitIndex;

    }

    public int hitCount() {

        return this.hits.length;

    }

    public double speed() {

        return this.speed;

    }

}
