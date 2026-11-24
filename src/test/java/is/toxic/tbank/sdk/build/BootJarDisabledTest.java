package is.toxic.tbank.sdk.build;

import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Следит за сборкой: в {@code build.gradle.kts} отключён {@code bootJar} —
 * библиотека публикуется как обычный jar, а не как исполняемое Spring Boot-приложение.
 */
class BootJarDisabledTest {

    @Test
    void bootJarDisabled() throws IOException {
        File gradleFile = new File(System.getProperty("user.dir"), "../build.gradle.kts");
        if (!gradleFile.exists()) {
            gradleFile = new File(System.getProperty("user.dir"), "build.gradle.kts");
        }
        String content = Files.readString(gradleFile.toPath());
        assertThat(content).contains("bootJar");
        assertThat(content).contains("enabled = false");
    }
}
