package uz.dostlar;

import javax.sound.sampled.*;
import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/** Ovozli xabar: 8 kHz mono, eng ko'pi 10 soniya. */
public final class Voice {
    private static final AudioFormat FORMAT = new AudioFormat(8000, 16, 1, true, false);
    private static volatile boolean recording;

    public static boolean recording() {
        return recording;
    }

    public static void stop() {
        recording = false;
    }

    public static void record(Consumer<String> done, Runnable failed) {
        recording = true;
        CompletableFuture.runAsync(() -> {
            try (TargetDataLine line = AudioSystem.getTargetDataLine(FORMAT)) {
                line.open(FORMAT);
                line.start();
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[1600];
                while (recording && out.size() < 160_000) {
                    int n = line.read(buffer, 0, buffer.length);
                    out.write(buffer, 0, n);
                }
                recording = false;
                done.accept(Base64.getEncoder().encodeToString(out.toByteArray()));
            } catch (Exception e) {
                recording = false;
                failed.run();
            }
        });
    }

    public static void play(String base64) {
        CompletableFuture.runAsync(() -> {
            try (SourceDataLine line = AudioSystem.getSourceDataLine(FORMAT)) {
                byte[] data = Base64.getDecoder().decode(base64);
                line.open(FORMAT);
                line.start();
                line.write(data, 0, data.length - data.length % 2);
                line.drain();
            } catch (Exception ignored) {
            }
        });
    }
}
