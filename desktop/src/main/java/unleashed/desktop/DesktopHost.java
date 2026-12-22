package unleashed.desktop;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import javax.sound.midi.MidiSystem;
import javax.sound.midi.Sequence;
import unleashed.port.Host;
import unleashed.port.SoundPlayer;

/** The desktop Host: game files from a jar or folder, frames kept in memory (and optionally dumped), silent sound. */
final class DesktopHost implements Host {
    private final GameFiles files;
    private final int width;
    private final int height;
    private final File storageDir;
    private final File framesDir;
    private final ExecutorService frameWriter;
    private final CountDownLatch exited = new CountDownLatch(1);
    private long startNanos;
    private volatile FixedClock fixedClock;
    private FrameHashes hashes;

    private final Object frameLock = new Object();
    private int[] latest;
    private int latestWidth;
    private int latestHeight;
    private long frames;
    private volatile Runnable frameListener;

    DesktopHost(GameFiles files, int width, int height, File storageDir, File framesDir) {
        this.files = files;
        this.width = width;
        this.height = height;
        this.storageDir = storageDir;
        this.framesDir = framesDir;
        if (framesDir != null) {
            framesDir.mkdirs();
            frameWriter = Executors.newSingleThreadExecutor();
        } else {
            frameWriter = null;
        }
    }

    void setStartNanos(long nanos) {
        startNanos = nanos;
    }

    /** --fixed-clock: frame times come from the virtual clock. */
    void setFixedClock(FixedClock clock) {
        fixedClock = clock;
    }

    /** --hashes: keep the SHA-1 of every presented frame, written to {@code file} at the end. */
    void recordHashes(File file) {
        hashes = new FrameHashes(file);
    }

    /** Seconds since the start: of the virtual clock with --fixed-clock, else real time. */
    private double elapsedSeconds() {
        FixedClock c = fixedClock;
        return c != null ? c.elapsedMs() / 1e3 : (System.nanoTime() - startNanos) / 1e9;
    }

    @Override
    public int screenWidth() {
        return width;
    }

    @Override
    public int screenHeight() {
        return height;
    }

    @Override
    public void present(int[] argb, int w, int h) {
        long n;
        synchronized (frameLock) {
            if (latest == null || latest.length != w * h) {
                latest = new int[w * h];
            }
            System.arraycopy(argb, 0, latest, 0, w * h);
            latestWidth = w;
            latestHeight = h;
            n = ++frames;
            if (hashes != null) {
                hashes.add(n, elapsedSeconds(), argb, w, h);
            }
        }
        if (frameWriter != null) {
            final int[] copy = argb.clone();
            final double t = elapsedSeconds();
            final long index = n;
            frameWriter.submit(() -> {
                try {
                    write(copy, w, h, new File(framesDir, String.format(Locale.ROOT, "f%06d_%08.3f.png", index, t)));
                } catch (IOException e) {
                    e.printStackTrace();
                }
            });
        }
        Runnable l = frameListener;
        if (l != null) {
            l.run();
        }
    }

    void setFrameListener(Runnable r) {
        frameListener = r;
    }

    /** A copy of the latest frame as an image, or null before the first frame. */
    BufferedImage latestImage() {
        synchronized (frameLock) {
            if (latest == null) {
                return null;
            }
            BufferedImage img = new BufferedImage(latestWidth, latestHeight, BufferedImage.TYPE_INT_RGB);
            img.setRGB(0, 0, latestWidth, latestHeight, latest, 0, latestWidth);
            return img;
        }
    }

    void saveLatest(File file) throws IOException {
        BufferedImage img = latestImage();
        if (img == null) {
            System.err.println("no frame yet for " + file);
            return;
        }
        ImageIO.write(img, "png", file);
    }

    private static void write(int[] argb, int w, int h, File file) throws IOException {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        img.setRGB(0, 0, w, h, argb, 0, w);
        ImageIO.write(img, "png", file);
    }

    long frameCount() {
        synchronized (frameLock) {
            return frames;
        }
    }

    void finishFrameDumps() throws InterruptedException, IOException {
        synchronized (frameLock) {
            if (hashes != null) {
                hashes.write();
            }
        }
        if (frameWriter != null) {
            frameWriter.shutdown();
            frameWriter.awaitTermination(60, TimeUnit.SECONDS);
        }
    }

    @Override
    public InputStream openResource(String path) {
        return files.open(path);
    }

    @Override
    public String appProperty(String key) {
        return files.property(key);
    }

    @Override
    public File storageDir() {
        return storageDir;
    }

    private final java.util.concurrent.atomic.AtomicInteger sounds = new java.util.concurrent.atomic.AtomicInteger();

    @Override
    public SoundPlayer createSoundPlayer(byte[] data, String mimeType) {
        sounds.incrementAndGet();
        return new TimedSilentSound(durationMicros(data, mimeType));
    }

    int soundCount() {
        return sounds.get();
    }

    /** A MIDI file's length (parsed with javax.sound.midi, no sound device needed), or 0. */
    private static long durationMicros(byte[] data, String mimeType) {
        if (mimeType != null && mimeType.toLowerCase(Locale.ROOT).contains("mid")) {
            try {
                Sequence s = MidiSystem.getSequence(new ByteArrayInputStream(data));
                return s.getMicrosecondLength();
            } catch (Exception e) {
                return 0;
            }
        }
        return 0;
    }

    @Override
    public void exit() {
        unleashed.stages.pack.StageOverride.finishTestPlay(); // --test-stage: the trail complete, as the apps do
        exited.countDown();
    }

    boolean hasExited() {
        return exited.getCount() == 0;
    }

    void awaitExit() throws InterruptedException {
        exited.await();
    }

    /** Now in nanoseconds, on the game's clock (unleashed.port.Clock: the fixed clock with --fixed-clock). */
    private static long nowNanos() {
        return unleashed.port.Clock.millis() * 1_000_000L;
    }

    /** Plays nothing, but reports "playing" for as long as the sound would last (on the game's clock). */
    static final class TimedSilentSound implements SoundPlayer {
        private final long durationMicros;
        private int loops = 1;
        private long startedAt = -1;
        private long playedMicros;

        TimedSilentSound(long durationMicros) {
            this.durationMicros = durationMicros;
        }

        @Override
        public void prefetch() {
        }

        @Override
        public synchronized void start() {
            if (startedAt < 0) {
                if (!isPlayingAt(nowNanos())) {
                    playedMicros = 0; // finished before: play again from the start
                }
                startedAt = nowNanos();
            }
        }

        @Override
        public synchronized void stop() {
            if (startedAt >= 0) {
                playedMicros += (nowNanos() - startedAt) / 1000;
                startedAt = -1;
            }
        }

        @Override
        public synchronized void close() {
            startedAt = -1;
        }

        @Override
        public synchronized void setLoopCount(int count) {
            loops = count;
        }

        @Override
        public void setVolume(int level) {
        }

        @Override
        public synchronized boolean isPlaying() {
            return startedAt >= 0 && isPlayingAt(nowNanos());
        }

        private boolean isPlayingAt(long now) {
            if (loops == -1) {
                return true;
            }
            long played = playedMicros + (startedAt >= 0 ? (now - startedAt) / 1000 : 0);
            return played < durationMicros * Math.max(1, loops);
        }
    }
}
