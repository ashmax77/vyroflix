package com.vyroflix.encoding.transcoder;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

class FfmpegServiceTest {

    private static final Duration FAST_ENOUGH = Duration.ofSeconds(30);

    @Test
    @DisplayName("Completes when the child process writes more output than the OS pipe buffer holds")
    void completesWithVerboseOutput() {
        assertTimeoutPreemptively(FAST_ENOUGH,
                () -> FfmpegService.runProcess(noisyCommand(0), 2, TimeUnit.MINUTES));
    }

    @Test
    @DisplayName("Reports a non-zero exit code as a failure")
    void reportsNonZeroExit() {
        assertThatThrownBy(() -> FfmpegService.runProcess(noisyCommand(3), 2, TimeUnit.MINUTES))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("3");
    }

    @Test
    @DisplayName("Still reports the exit code when the output is not valid UTF-8")
    void reportsExitCodeWhenOutputIsNotUtf8() {
        assertThatThrownBy(() -> FfmpegService.runProcess(command(BinaryOutputProcess.class, 4), 2, TimeUnit.MINUTES))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("status code: 4");
    }

    private static List<String> command(Class<?> main, int exitCode) {
        String java = ProcessHandle.current().info().command().orElse("java");
        return List.of(java, "-cp", System.getProperty("java.class.path"), main.getName(), String.valueOf(exitCode));
    }

    /** Writes bytes that are invalid UTF-8, as FFmpeg does for metadata in other encodings. */
    public static final class BinaryOutputProcess {
        public static void main(String[] args) {
            System.err.write(new byte[] {'o', 'k', ' ', (byte) 0xFF, (byte) 0xFE, (byte) 0xC3, '\n'}, 0, 7);
            System.err.flush();
            System.exit(Integer.parseInt(args[0]));
        }
    }

    /** Runs {@link NoisyProcess} in a child JVM so the test behaves the same on Windows and Linux. */
    private static List<String> noisyCommand(int exitCode) {
        String java = ProcessHandle.current().info().command().orElse("java");
        return List.of(java, "-cp", System.getProperty("java.class.path"),
                NoisyProcess.class.getName(), String.valueOf(exitCode));
    }

    /** Mimics FFmpeg's progress output: several megabytes on stderr before exiting. */
    public static final class NoisyProcess {
        public static void main(String[] args) {
            String line = "frame= 1234 fps= 48 q=28.0 size=  2048kB time=00:00:51.20 bitrate= 327.7kbits/s speed=2.0x";
            for (int i = 0; i < 40_000; i++) {
                System.err.println(line);
            }
            System.exit(Integer.parseInt(args[0]));
        }
    }
}
