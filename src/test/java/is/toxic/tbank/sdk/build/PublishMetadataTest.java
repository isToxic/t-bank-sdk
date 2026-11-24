package is.toxic.tbank.sdk.build;

import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Следит за сборкой: публикация в Maven настраивается с обязательной метадатой —
 * {@code MavenPublication}, лицензии, разработчики и SCM.
 */
class PublishMetadataTest {

    @Test
    void publishHasMetadata() throws IOException {
        File gradleFile = new File(System.getProperty("user.dir"), "build.gradle.kts");
        String content = Files.readString(gradleFile.toPath());
        assertThat(content).contains("MavenPublication");
        assertThat(content).contains("licenses");
        assertThat(content).contains("developers");
        assertThat(content).contains("scm");
    }
}
