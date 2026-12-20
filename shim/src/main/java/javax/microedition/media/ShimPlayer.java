package javax.microedition.media;

import java.util.Vector;
import javax.microedition.media.control.VolumeControl;
import unleashed.port.Host;
import unleashed.port.Port;
import unleashed.port.SoundPlayer;

/**
 * The shim's Player: MIDP's state machine over a platform {@link SoundPlayer}.
 *
 * <p>The end of a sound is noticed when the state is asked for (or on the next start): a
 * STARTED player whose sound is no longer playing goes back to PREFETCHED and sends
 * END_OF_MEDIA. While the application is paused ({@link #suspendAll}), started sounds are
 * stopped and resumed afterwards, and they keep reporting STARTED.
 */
final class ShimPlayer implements Player, VolumeControl {
    private static final Vector live = new Vector();

    private final String contentType;
    private byte[] data;
    private SoundPlayer sound;
    private int state = UNREALIZED;
    private int loopCount = 1;
    private int level = 100;
    private boolean muted;
    private boolean suspended;
    private final Vector listeners = new Vector();

    ShimPlayer(byte[] data, String contentType) {
        this.data = data;
        this.contentType = contentType;
        synchronized (live) {
            live.addElement(this);
        }
    }

    private void checkNotClosed() {
        if (state == CLOSED) {
            throw new IllegalStateException("closed");
        }
    }

    public synchronized void realize() throws MediaException {
        checkNotClosed();
        if (state == UNREALIZED) {
            Host host = Port.host();
            sound = host != null ? host.createSoundPlayer(data, contentType) : new SilentSound();
            if (sound == null) {
                sound = new SilentSound();
            }
            sound.setLoopCount(loopCount);
            sound.setVolume(muted ? 0 : level);
            state = REALIZED;
        }
    }

    public synchronized void prefetch() throws MediaException {
        checkNotClosed();
        if (state == UNREALIZED) {
            realize();
        }
        if (state == REALIZED) {
            sound.prefetch();
            state = PREFETCHED;
        }
    }

    public void start() throws MediaException {
        boolean started = false;
        synchronized (this) {
            checkNotClosed();
            checkEnd();
            if (state < PREFETCHED) {
                prefetch();
            }
            if (state == PREFETCHED) {
                if (!suspendedAll) {
                    sound.start();
                } else {
                    suspended = true;
                }
                state = STARTED;
                started = true;
            }
        }
        if (started) {
            fire(PlayerListener.STARTED, Long.valueOf(getMediaTime()));
        }
    }

    public void stop() throws MediaException {
        boolean stopped = false;
        synchronized (this) {
            checkNotClosed();
            if (state == STARTED) {
                sound.stop();
                suspended = false;
                state = PREFETCHED;
                stopped = true;
            }
        }
        if (stopped) {
            fire(PlayerListener.STOPPED, Long.valueOf(getMediaTime()));
        }
    }

    public synchronized void deallocate() {
        checkNotClosed();
        if (state == STARTED) {
            try {
                stop();
            } catch (MediaException e) {
                // cannot happen
            }
        }
        if (state == PREFETCHED) {
            state = REALIZED;
        }
    }

    public void close() {
        synchronized (this) {
            if (state == CLOSED) {
                return;
            }
            if (sound != null) {
                sound.close();
                sound = null;
            }
            data = null;
            state = CLOSED;
        }
        synchronized (live) {
            live.removeElement(this);
        }
        fire(PlayerListener.CLOSED, null);
    }

    public synchronized long setMediaTime(long now) throws MediaException {
        checkNotClosed();
        if (state == UNREALIZED) {
            throw new IllegalStateException("unrealized");
        }
        throw new MediaException("setMediaTime is not supported");
    }

    public synchronized long getMediaTime() {
        checkNotClosed();
        return TIME_UNKNOWN;
    }

    public int getState() {
        checkEnd();
        return state;
    }

    public synchronized long getDuration() {
        checkNotClosed();
        return TIME_UNKNOWN;
    }

    public String getContentType() {
        checkNotClosed();
        if (state == UNREALIZED) {
            throw new IllegalStateException("unrealized");
        }
        return contentType;
    }

    public synchronized void setLoopCount(int count) {
        checkNotClosed();
        if (state == STARTED) {
            throw new IllegalStateException("started");
        }
        if (count == 0 || count < -1) {
            throw new IllegalArgumentException("loop count " + count);
        }
        loopCount = count;
        if (sound != null) {
            sound.setLoopCount(count);
        }
    }

    public void addPlayerListener(PlayerListener l) {
        checkNotClosed();
        if (l != null && !listeners.contains(l)) {
            listeners.addElement(l);
        }
    }

    public void removePlayerListener(PlayerListener l) {
        checkNotClosed();
        listeners.removeElement(l);
    }

    public synchronized Control getControl(String controlType) {
        if (controlType == null) {
            throw new IllegalArgumentException();
        }
        if (state == UNREALIZED || state == CLOSED) {
            throw new IllegalStateException("unrealized or closed");
        }
        if (controlType.equals("VolumeControl") || controlType.equals("javax.microedition.media.control.VolumeControl")) {
            return this;
        }
        return null;
    }

    public synchronized Control[] getControls() {
        if (state == UNREALIZED || state == CLOSED) {
            throw new IllegalStateException("unrealized or closed");
        }
        return new Control[] {this};
    }

    // ---------------------------------------------------------------- VolumeControl

    public synchronized void setMute(boolean mute) {
        if (mute != muted) {
            muted = mute;
            if (sound != null) {
                sound.setVolume(muted ? 0 : level);
            }
        }
    }

    public synchronized boolean isMuted() {
        return muted;
    }

    public synchronized int setLevel(int newLevel) {
        newLevel = Math.max(0, Math.min(100, newLevel));
        level = newLevel;
        if (sound != null && !muted) {
            sound.setVolume(level);
        }
        return level;
    }

    public synchronized int getLevel() {
        return muted ? -1 : level;
    }

    // ---------------------------------------------------------------- internals

    /** A STARTED player whose sound ended goes back to PREFETCHED (END_OF_MEDIA). */
    private void checkEnd() {
        boolean ended = false;
        synchronized (this) {
            if (state == STARTED && !suspended && !suspendedAll && sound != null && !sound.isPlaying()) {
                state = PREFETCHED;
                ended = true;
            }
        }
        if (ended) {
            fire(PlayerListener.END_OF_MEDIA, Long.valueOf(TIME_UNKNOWN));
        }
    }

    private void fire(String event, Object data) {
        Vector copy;
        synchronized (this) {
            if (listeners.isEmpty()) {
                return;
            }
            copy = (Vector) listeners.clone();
        }
        for (int i = 0; i < copy.size(); i++) {
            try {
                ((PlayerListener) copy.elementAt(i)).playerUpdate(this, event, data);
            } catch (RuntimeException e) {
                e.printStackTrace();
            }
        }
    }

    private static boolean suspendedAll;

    /** The application went to the background: stop every playing sound (they stay STARTED). */
    static void suspendAll() {
        Object[] players;
        synchronized (live) {
            suspendedAll = true;
            players = new Object[live.size()];
            live.copyInto(players);
        }
        for (int i = 0; i < players.length; i++) {
            ShimPlayer p = (ShimPlayer) players[i];
            synchronized (p) {
                if (p.state == STARTED && !p.suspended) {
                    // Check the end first, so a sound that already finished is not resumed.
                    if (p.sound.isPlaying()) {
                        p.sound.stop();
                        p.suspended = true;
                    }
                }
            }
        }
    }

    /** The application came back: restart the sounds {@link #suspendAll} stopped. */
    static void resumeAll() {
        Object[] players;
        synchronized (live) {
            suspendedAll = false;
            players = new Object[live.size()];
            live.copyInto(players);
        }
        for (int i = 0; i < players.length; i++) {
            ShimPlayer p = (ShimPlayer) players[i];
            synchronized (p) {
                if (p.state == STARTED && p.suspended) {
                    p.suspended = false;
                    p.sound.start();
                }
            }
        }
    }

    /** Used when no platform is set (tests): plays nothing and ends at once. */
    static final class SilentSound implements SoundPlayer {
        public void prefetch() {
        }

        public void start() {
        }

        public void stop() {
        }

        public void close() {
        }

        public void setLoopCount(int count) {
        }

        public void setVolume(int level) {
        }

        public boolean isPlaying() {
            return false;
        }
    }
}
