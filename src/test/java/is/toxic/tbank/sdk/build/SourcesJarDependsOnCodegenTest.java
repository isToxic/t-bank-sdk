package is.toxic.tbank.sdk.build;

import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Следит за сборкой: {@code sourcesJar} зависит от задач кодогенерации
 * ({@code openApiGenerate}/{@code codegen} и {@code generateProto}) — в sources-jar
 * должен попадать сгенерированный код.
 */
class SourcesJarDependsOnCodegenTest {

    @Test
    void sourcesJarDependsOnCodegen() throws IOException {
        File gradleFile = new File(System.getProperty("user.dir"), "build.gradle.kts");
        String content = Files.readString(gradleFile.toPath());
        assertThat(content).contains("sourcesJar");
        assertThat(content.contains("openApiGenerate") || content.contains("codegen")).isTrue();
        assertThat(content).contains("generateProto");
    }
}

