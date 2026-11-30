package com.vyroflix.encoding.transcoder;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FfmpegServiceTempFileTest {

    @Test
    @DisplayName("Removes its temp log and reports the timeout when the process has to be killed")
    void cleansUpAfterTimeout() throws Exception {
        long before = tempLogCount();

        assertThatThrownBy(() -> FfmpegService.runProcess(sleepingCommand(), 1, TimeUnit.SECONDS))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("timed out");

        assertThat(tempLogCount()).isEqualTo(before);
    }

    @Test
    @DisplayName("Removes its temp log and keeps the interrupt when the waiting thread is interrupted")
    void cleansUpAfterInterrupt() throws Exception {
        long before = tempLogCount();
        AtomicReference<Throwable> thrown = new AtomicReference<>();
        Thread worker = new Thread(() -> {
            try {
                FfmpegService.runProcess(sleepingCommand(), 1, TimeUnit.MINUTES);
            } catch (Throwable t) {
                thrown.set(t);
            }
        });
        worker.start();

        // The worker creates its temp log just before launching the process, so wait until FFmpeg is running.
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (tempLogCount() == before && System.nanoTime() < deadline) {
            Thread.onSpinWait();
        }
        worker.interrupt();
        worker.join(TimeUnit.SECONDS.toMillis(30));

        assertThat(worker.isAlive()).isFalse();
        assertThat(thrown.get()).isInstanceOf(InterruptedException.class);
        assertThat(tempLogCount()).isEqualTo(before);
    }

    private static long tempLogCount() throws IOException {
        try (DirectoryStream<Path> logs = Files.newDirectoryStream(
                Path.of(System.getProperty("java.io.tmpdir")), "vyroflix-ffmpeg-*.log")) {
            long count = 0;
            for (Path ignored : logs) {
                count++;
            }
            return count;
        }
    }

    private static List<String> sleepingCommand() {
        String java = ProcessHandle.current().info().command().orElse("java");
        return List.of(java, "-cp", System.getProperty("java.class.path"), SleepingProcess.class.getName());
    }

    public static final class SleepingProcess {
        public static void main(String[] args) throws InterruptedException {
            Thread.sleep(TimeUnit.MINUTES.toMillis(5));
        }
    }
}
