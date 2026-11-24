package is.toxic.tbank.sdk.build;

import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Следит за сборкой: в source set {@code main} наряду с {@code src/main/java}
 * включены каталоги с сгенерированным кодом OpenAPI и protobuf.
 */
class SourceSetsTest {

    @Test
    void buildGradleHasGeneratedSourceSets() throws IOException {
        File gradleFile = new File(System.getProperty("user.dir"), "build.gradle.kts");
        String content = Files.readString(gradleFile.toPath());
        assertThat(content).contains("generated/sources/open-api");
        assertThat(content).contains("generated/sources/proto");
        assertThat(content).contains("src/main/java");
    }
}
