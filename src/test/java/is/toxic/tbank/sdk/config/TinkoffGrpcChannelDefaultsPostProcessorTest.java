package is.toxic.tbank.sdk.config;

import org.junit.jupiter.api.Test;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Проверяет {@link TinkoffGrpcChannelDefaultsPostProcessor}: канал {@code t-bank} получает
 * адрес по умолчанию в зависимости от режима или пользовательского URL.
 *
 * <p>PostProcessor выполняется до связывания свойств, поэтому проверяется напрямую через
 * {@link TinkoffGrpcChannelDefaultsPostProcessor#applyDefaults(org.springframework.core.env.ConfigurableEnvironment)}.
 */
class TinkoffGrpcChannelDefaultsPostProcessorTest {

    private static final String TARGET_PROPERTY =
            TinkoffGrpcChannelDefaultsPostProcessor.CHANNEL_TARGET_PROPERTY;

    /**
     * Без настроек канал указывает на боевой контур {@code invest-public-api.tinkoff.ru:443}.
     */
    @Test
    void defaultsChannelToProdHost() {
        StandardEnvironment environment = new StandardEnvironment();

        TinkoffGrpcChannelDefaultsPostProcessor.applyDefaults(environment);

        assertThat(environment.getProperty(TARGET_PROPERTY))
                .isEqualTo("static://invest-public-api.tinkoff.ru:443");
    }

    /**
     * Режим {@code sandbox} задаёт адрес песочницы {@code sandbox-invest-public-api.tinkoff.ru:443}.
     */
    @Test
    void sandboxModeSelectsSandboxHost() {
        StandardEnvironment environment = environmentWith(Map.of(TinkoffProperties.MODE_PROPERTY, "sandbox"));

        TinkoffGrpcChannelDefaultsPostProcessor.applyDefaults(environment);

        assertThat(environment.getProperty(TARGET_PROPERTY))
                .isEqualTo("static://sandbox-invest-public-api.tinkoff.ru:443");
    }

    /**
     * Пользовательский URL определяет адрес канала: используется хост и порт без схемы и пути.
     */
    @Test
    void customUrlDrivesChannelTarget() {
        StandardEnvironment environment = environmentWith(Map.of(
                TinkoffProperties.URL_PROPERTY, "https://gateway.example.com:8443/invest",
                TinkoffProperties.MODE_PROPERTY, "sandbox"));

        TinkoffGrpcChannelDefaultsPostProcessor.applyDefaults(environment);

        assertThat(environment.getProperty(TARGET_PROPERTY))
                .isEqualTo("static://gateway.example.com:8443");
    }

    /**
     * Пустой URL игнорируется — адрес берётся из режима.
     */
    @Test
    void blankUrlFallsBackToMode() {
        StandardEnvironment environment = environmentWith(Map.of(
                TinkoffProperties.URL_PROPERTY, "   ",
                TinkoffProperties.MODE_PROPERTY, "sandbox"));

        TinkoffGrpcChannelDefaultsPostProcessor.applyDefaults(environment);

        assertThat(environment.getProperty(TARGET_PROPERTY))
                .isEqualTo("static://sandbox-invest-public-api.tinkoff.ru:443");
    }

    /**
     * Явно заданный адрес канала имеет высший приоритет и не перезаписывается.
     */
    @Test
    void explicitChannelTargetIsNotOverridden() {
        StandardEnvironment environment = environmentWith(Map.of(
                TARGET_PROPERTY, "static://my-proxy.example.com:9000",
                TinkoffProperties.MODE_PROPERTY, "sandbox"));

        TinkoffGrpcChannelDefaultsPostProcessor.applyDefaults(environment);

        assertThat(environment.getProperty(TARGET_PROPERTY))
                .isEqualTo("static://my-proxy.example.com:9000");
    }

    /**
     * Некорректный URL не приводит к падению старта: ошибка остаётся за валидацией свойств.
     */
    @Test
    void invalidUrlDoesNotAddDefaultTarget() {
        StandardEnvironment environment = environmentWith(Map.of(TinkoffProperties.URL_PROPERTY, "not a url"));

        TinkoffGrpcChannelDefaultsPostProcessor.applyDefaults(environment);

        assertThat(environment.getProperty(TARGET_PROPERTY)).isNull();
        assertThat(environment.getPropertySources()
                .contains(TinkoffGrpcChannelDefaultsPostProcessor.PROPERTY_SOURCE_NAME)).isFalse();
    }

    /**
     * Источник значений по умолчанию регистрируется в окружении.
     */
    @Test
    void defaultPropertySourceIsRegistered() {
        StandardEnvironment environment = new StandardEnvironment();

        TinkoffGrpcChannelDefaultsPostProcessor.applyDefaults(environment);

        assertThat(environment.getPropertySources()
                .contains(TinkoffGrpcChannelDefaultsPostProcessor.PROPERTY_SOURCE_NAME)).isTrue();
    }

    /**
     * Повторный вызов не добавляет второй источник значений по умолчанию.
     */
    @Test
    void applyDefaultsIsIdempotent() {
        StandardEnvironment environment = new StandardEnvironment();

        TinkoffGrpcChannelDefaultsPostProcessor.applyDefaults(environment);
        TinkoffGrpcChannelDefaultsPostProcessor.applyDefaults(environment);

        long count = environment.getPropertySources().stream()
                .filter(source -> TinkoffGrpcChannelDefaultsPostProcessor.PROPERTY_SOURCE_NAME.equals(source.getName()))
                .count();
        assertThat(count).isEqualTo(1);
    }

    /**
     * Регистрирует свойства окружения, эквивалентные записям в {@code application.yaml}.
     */
    private static StandardEnvironment environmentWith(Map<String, Object> properties) {
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(new MapPropertySource("test", properties));
        return environment;
    }
}
