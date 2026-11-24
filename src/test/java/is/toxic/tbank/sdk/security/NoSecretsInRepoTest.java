package is.toxic.tbank.sdk.security;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Страж репозитория: в исходники не должны попадать токены, а служебные артефакты
 * сборки — игнорироваться git.
 *
 * <p>Пути разрешаются относительно {@code user.dir} (рабочий каталог тестов Gradle),
 * поэтому проверки одинаково работают на любой машине и в CI.
 */
class NoSecretsInRepoTest {

    private static final Path PROJECT_ROOT = Path.of(System.getProperty("user.dir"));

    @Test
    void gradlePropertiesHasNoRealTokens() throws IOException {
        Path gradleProps = PROJECT_ROOT.resolve("gradle.properties");
        // Файл может отсутствовать в чистом checkout — тогда проверять нечего.
        if (Files.exists(gradleProps)) {
            String content = Files.readString(gradleProps);
            assertThat(content)
                    .as("gradle.properties must not contain access tokens")
                    .doesNotContain("ghp_")
                    .doesNotContain("github_pat_")
                    .doesNotContain("glpat-");
        }
    }

    @Test
    void gitignoreCoversBuildArtifacts() throws IOException {
        Path gitignore = PROJECT_ROOT.resolve(".gitignore");
        assertThat(gitignore)
                .as("repository must ship a .gitignore")
                .exists()
                .isRegularFile();

        String content = Files.readString(gitignore);
        assertThat(content)
                .as(".gitignore must exclude build output")
                .contains("build/")
                .contains(".gradle");
    }
}
