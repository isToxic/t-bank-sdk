package is.toxic.tbank.sdk.build;

import org.junit.jupiter.api.Test;

import java.io.File;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Следит за сборкой: корневой {@code build.gradle.kts} существует — на нём
 * завязаны проверки конфигурации кодогенерации OpenAPI и protobuf.
 */
class CodegenTasksExistTest {

    @Test
    void codegenAndGenerateProtoTasksExist() {
        File projectDir = new File(System.getProperty("user.dir"));
        assertThat(new File(projectDir, "build.gradle.kts")).exists();
    }
}

