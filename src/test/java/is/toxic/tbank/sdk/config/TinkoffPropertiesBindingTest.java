package is.toxic.tbank.sdk.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Проверяет связывание свойств {@code platforms.t-bank.*} и поведение адреса сервиса.
 *
 * <p>Проверяются: значения по умолчанию, выбор режима {@code prod}/{@code sandbox},
 * приоритет собственного {@code url} над режимом, нормализация адреса и fail-fast
 * при пустом токене либо некорректном значении.
 */
class TinkoffPropertiesBindingTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(TestConfig.class)
            .withPropertyValues(
                    "platforms.t-bank.url=https://invest-public-api.tinkoff.ru/rest",
                    "platforms.t-bank.token=test-token-123"
            );

    /**
     * Собственный {@code url} применяется точно в заданном виде.
     */
    @Test
    void bindsProperties() {
        contextRunner.run(context -> {
            TinkoffProperties props = context.getBean(TinkoffProperties.class);
            assertThat(props.getUrl()).isEqualTo("https://invest-public-api.tinkoff.ru/rest");
            assertThat(props.getToken()).isEqualTo("test-token-123");
        });
    }

    /**
     * Без {@code url} и {@code mode} используется боевой контур.
     */
    @Test
    void defaultsToProdMode() {
        runnerWithTokenOnly("platforms.t-bank.token=test-token-123").run(context -> {
            TinkoffProperties props = context.getBean(TinkoffProperties.class);
            assertThat(props.resolvedMode()).isEqualTo(TinkoffMode.PROD);
            assertThat(props.getUrl()).isEqualTo("https://invest-public-api.tinkoff.ru/rest");
            assertThat(props.grpcAuthority()).isEqualTo("invest-public-api.tinkoff.ru:443");
        });
    }

    /**
     * Режим {@code sandbox} задаёт адрес тестового контура для REST и gRPC.
     */
    @Test
    void bindsSandboxMode() {
        runnerWithTokenOnly("platforms.t-bank.token=test-token-123", "platforms.t-bank.mode=sandbox")
                .run(context -> {
                    TinkoffProperties props = context.getBean(TinkoffProperties.class);
                    assertThat(props.resolvedMode()).isEqualTo(TinkoffMode.SANDBOX);
                    assertThat(props.getUrl()).isEqualTo("https://sandbox-invest-public-api.tinkoff.ru/rest");
                    assertThat(props.grpcAuthority()).isEqualTo("sandbox-invest-public-api.tinkoff.ru:443");
                });
    }

    /**
     * Имя режима не чувствительно к регистру.
     */
    @Test
    void bindsModeCaseInsensitively() {
        runnerWithTokenOnly("platforms.t-bank.token=test-token-123", "platforms.t-bank.mode=SANDBOX")
                .run(context -> assertThat(context.getBean(TinkoffProperties.class).resolvedMode())
                        .isEqualTo(TinkoffMode.SANDBOX));
    }

    /**
     * Пустое значение режима трактуется как {@code prod}.
     */
    @Test
    void blankModeFallsBackToProd() {
        runnerWithTokenOnly("platforms.t-bank.token=test-token-123", "platforms.t-bank.mode=")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(TinkoffProperties.class).resolvedMode()).isEqualTo(TinkoffMode.PROD);
                });
    }

    /**
     * Некорректное значение режима приводит к ошибке старта с понятным сообщением.
     */
    @Test
    void failsFastOnUnknownMode() {
        runnerWithTokenOnly("platforms.t-bank.token=test-token-123", "platforms.t-bank.mode=stage")
                .run(context -> {
                    assertThat(context).hasFailed();
                    // Ошибку конвертации enum формирует binder: путь свойства виден в цепочке причин.
                    assertThat(context.getStartupFailure())
                            .hasStackTraceContaining(TinkoffProperties.MODE_PROPERTY);
                });
    }

    /**
     * Собственный {@code url} имеет приоритет над режимом.
     */
    @Test
    void customUrlOverridesMode() {
        runnerWithTokenOnly(
                "platforms.t-bank.token=test-token-123",
                "platforms.t-bank.mode=sandbox",
                "platforms.t-bank.url=https://gateway.example.com/invest")
                .run(context -> {
                    TinkoffProperties props = context.getBean(TinkoffProperties.class);
                    assertThat(props.getUrl()).isEqualTo("https://gateway.example.com/invest");
                    assertThat(props.grpcAuthority()).isEqualTo("gateway.example.com:443");
                });
    }

    /**
     * Порт из собственного {@code url} используется в адресе gRPC.
     */
    @Test
    void customUrlPortIsUsedForGrpc() {
        runnerWithTokenOnly(
                "platforms.t-bank.token=test-token-123",
                "platforms.t-bank.url=http://localhost:8080/rest")
                .run(context -> assertThat(context.getBean(TinkoffProperties.class).grpcAuthority())
                        .isEqualTo("localhost:8080"));
    }

    /**
     * Пустой {@code url} не считается ошибкой: клиент возвращается к адресу режима.
     */
    @Test
    void blankUrlFallsBackToMode() {
        runnerWithTokenOnly("platforms.t-bank.token=test-token-123", "platforms.t-bank.url=   ")
                .run(context -> {
                    TinkoffProperties props = context.getBean(TinkoffProperties.class);
                    assertThat(props.isUrlConfigured()).isFalse();
                    assertThat(props.getUrl()).isEqualTo(TinkoffMode.PROD.restBaseUrl());
                });
    }

    /**
     * Завершающие слэши нормализуются, остальная часть адреса сохраняется без изменений.
     */
    @Test
    void trailingSlashesAreNormalized() {
        runnerWithTokenOnly(
                "platforms.t-bank.token=test-token-123",
                "platforms.t-bank.url=https://gateway.example.com/invest///")
                .run(context -> {
                    TinkoffProperties props = context.getBean(TinkoffProperties.class);
                    assertThat(props.getUrl()).isEqualTo("https://gateway.example.com/invest");
                    assertThat(props.getConfiguredUrl()).isEqualTo("https://gateway.example.com/invest///");
                });
    }

    /**
     * Адрес без схемы считается неполным и приводит к ошибке старта.
     */
    @Test
    void failsFastOnUrlWithoutScheme() {
        runnerWithTokenOnly(
                "platforms.t-bank.token=test-token-123",
                "platforms.t-bank.url=invest-public-api.tinkoff.ru/rest")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .rootCause()
                            .isInstanceOf(IllegalArgumentException.class)
                            .hasMessageContaining(TinkoffProperties.URL_PROPERTY)
                            .hasMessageContaining("scheme");
                });
    }

    /**
     * Схема, отличная от {@code http}/{@code https}, запрещена.
     */
    @Test
    void failsFastOnUnsupportedScheme() {
        runnerWithTokenOnly(
                "platforms.t-bank.token=test-token-123",
                "platforms.t-bank.url=ftp://invest-public-api.tinkoff.ru/rest")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .rootCause()
                            .hasMessageContaining(TinkoffProperties.URL_PROPERTY);
                });
    }

    /**
     * Адрес без хоста считается неполным.
     */
    @Test
    void failsFastOnUrlWithoutHost() {
        runnerWithTokenOnly(
                "platforms.t-bank.token=test-token-123",
                "platforms.t-bank.url=https://")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .rootCause()
                            .hasMessageContaining(TinkoffProperties.URL_PROPERTY);
                });
    }

    /**
     * Синтаксически некорректный адрес приводит к ошибке старта.
     */
    @Test
    void failsFastOnMalformedUrl() {
        runnerWithTokenOnly(
                "platforms.t-bank.token=test-token-123",
                "platforms.t-bank.url=https://bad host/rest")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .rootCause()
                            .hasMessageContaining(TinkoffProperties.URL_PROPERTY);
                });
    }

    /**
     * Пустой токен запрещён: приложение не стартует.
     */
    @Test
    void failsFastWhenTokenMissing() {
        new ApplicationContextRunner()
                .withUserConfiguration(TestConfig.class)
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .rootCause()
                            .isInstanceOf(IllegalArgumentException.class)
                            .hasMessageContaining(TinkoffProperties.TOKEN_PROPERTY);
                });
    }

    /**
     * Токен из пробелов считается пустым.
     */
    @Test
    void failsFastWhenTokenBlank() {
        new ApplicationContextRunner()
                .withUserConfiguration(TestConfig.class)
                .withPropertyValues("platforms.t-bank.token=   ")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .rootCause()
                            .isInstanceOf(IllegalArgumentException.class)
                            .hasMessageContaining(TinkoffProperties.TOKEN_PROPERTY);
                });
    }

    private ApplicationContextRunner runnerWithTokenOnly(String... properties) {
        return new ApplicationContextRunner()
                .withUserConfiguration(TestConfig.class)
                .withPropertyValues(properties);
    }

    /**
     * Минимальная конфигурация, включающая только связывание свойств.
     */
    @Configuration
    @EnableConfigurationProperties(TinkoffProperties.class)
    static class TestConfig {
    }
}
