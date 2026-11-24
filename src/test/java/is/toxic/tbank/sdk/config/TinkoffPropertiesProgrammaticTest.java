package is.toxic.tbank.sdk.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Проверяет программные способы задания адреса сервиса: конструкторы и builder.
 *
 * <p>Сценарии соответствуют конфигурационным: режим {@code prod}/{@code sandbox},
 * собственный URL с приоритетом над режимом, нормализация и сообщения об ошибках.
 */
class TinkoffPropertiesProgrammaticTest {

    /**
     * Конструктор с {@code url} применяет адрес как есть.
     */
    @Test
    void constructorWithUrlAppliesItVerbatim() {
        TinkoffProperties props = new TinkoffProperties("https://gateway.example.com/invest", "token-1");
        props.validate();

        assertThat(props.getUrl()).isEqualTo("https://gateway.example.com/invest");
        assertThat(props.grpcAuthority()).isEqualTo("gateway.example.com:443");
        assertThat(props.resolvedMode()).isEqualTo(TinkoffMode.PROD);
    }

    /**
     * Конструктор с режимом задаёт адрес контура без явного URL.
     */
    @Test
    void constructorWithModeResolvesSandboxAddress() {
        TinkoffProperties props = new TinkoffProperties(TinkoffMode.SANDBOX, "token-1");
        props.validate();

        assertThat(props.getUrl()).isEqualTo("https://sandbox-invest-public-api.tinkoff.ru/rest");
        assertThat(props.grpcAuthority()).isEqualTo("sandbox-invest-public-api.tinkoff.ru:443");
    }

    /**
     * Builder собирает свойства и выполняет валидацию в {@code build()}.
     */
    @Test
    void builderValidatesOnBuild() {
        TinkoffProperties props = TinkoffProperties.builder()
                .mode("sandbox")
                .token("token-1")
                .build();

        assertThat(props.resolvedMode()).isEqualTo(TinkoffMode.SANDBOX);
        assertThat(props.getUrl()).isEqualTo(TinkoffMode.SANDBOX.restBaseUrl());
    }

    /**
     * Builder не требует токена только в момент сборки — без токена сборка падает.
     */
    @Test
    void builderFailsWithoutToken() {
        assertThatThrownBy(() -> TinkoffProperties.builder().mode(TinkoffMode.PROD).build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(TinkoffProperties.TOKEN_PROPERTY);
    }

    /**
     * Builder принимает некорректный режим строкой с понятным сообщением.
     */
    @Test
    void builderRejectsUnknownModeString() {
        assertThatThrownBy(() -> TinkoffProperties.builder().mode("stage"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(TinkoffProperties.MODE_PROPERTY)
                .hasMessageContaining(TinkoffMode.allowedValues());
    }

    /**
     * Пустой URL в builder откатывает клиента на адрес режима.
     */
    @Test
    void builderTreatsBlankUrlAsUnset() {
        TinkoffProperties props = TinkoffProperties.builder()
                .url("  ")
                .mode(TinkoffMode.SANDBOX)
                .token("token-1")
                .build();

        assertThat(props.isUrlConfigured()).isFalse();
        assertThat(props.getUrl()).isEqualTo(TinkoffMode.SANDBOX.restBaseUrl());
    }

    /**
     * Некорректный URL в builder приводит к ошибке с полным путём свойства.
     */
    @Test
    void builderRejectsIncompleteUrl() {
        assertThatThrownBy(() -> TinkoffProperties.builder()
                .url("invest-public-api.tinkoff.ru/rest")
                .token("token-1")
                .build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(TinkoffProperties.URL_PROPERTY);
    }

    /**
     * Сеттеры позволяют переопределить адрес после создания свойств.
     */
    @Test
    void settersOverrideAddress() {
        TinkoffProperties props = new TinkoffProperties();
        props.setMode(TinkoffMode.SANDBOX);
        props.setToken("token-1");
        props.validate();

        assertThat(props.getUrl()).isEqualTo(TinkoffMode.SANDBOX.restBaseUrl());

        props.setUrl("https://mirror.example.com/rest/");
        assertThat(props.getUrl()).isEqualTo("https://mirror.example.com/rest");
        assertThat(props.grpcAuthority()).isEqualTo("mirror.example.com:443");
    }

    /**
     * Значение по умолчанию {@code DEFAULT_URL} совпадает с адресом боевого контура.
     */
    @Test
    @SuppressWarnings("deprecation")
    void defaultUrlConstantMatchesProdMode() {
        assertThat(TinkoffProperties.DEFAULT_URL).isEqualTo(TinkoffMode.PROD.restBaseUrl());
    }

    /**
     * {@code toString} не раскрывает токен.
     */
    @Test
    void toStringMasksToken() {
        TinkoffProperties props = new TinkoffProperties((String) null, "super-secret-token");

        assertThat(props).hasToString("TinkoffProperties(mode=PROD, url=default, token=***)");
    }

    /**
     * Режим {@code prod} указывает на боевой адрес {@code invest-public-api.tinkoff.ru:443}.
     */
    @Test
    void prodModeAddresses() {
        assertThat(TinkoffMode.PROD.authority()).isEqualTo("invest-public-api.tinkoff.ru:443");
        assertThat(TinkoffMode.PROD.grpcTarget()).isEqualTo("static://invest-public-api.tinkoff.ru:443");
        assertThat(TinkoffMode.PROD.restBaseUrl()).isEqualTo("https://invest-public-api.tinkoff.ru/rest");
    }

    /**
     * Режим {@code sandbox} указывает на адрес песочницы {@code sandbox-invest-public-api.tinkoff.ru:443}.
     */
    @Test
    void sandboxModeAddresses() {
        assertThat(TinkoffMode.SANDBOX.authority()).isEqualTo("sandbox-invest-public-api.tinkoff.ru:443");
        assertThat(TinkoffMode.SANDBOX.grpcTarget()).isEqualTo("static://sandbox-invest-public-api.tinkoff.ru:443");
        assertThat(TinkoffMode.SANDBOX.restBaseUrl()).isEqualTo("https://sandbox-invest-public-api.tinkoff.ru/rest");
    }

    /**
     * Разбор строкового значения режима не чувствителен к регистру и допускает пустое значение.
     */
    @Test
    void modeParsingIsLenient() {
        assertThat(TinkoffMode.fromString("PROD")).isEqualTo(TinkoffMode.PROD);
        assertThat(TinkoffMode.fromString(" sandbox ")).isEqualTo(TinkoffMode.SANDBOX);
        assertThat(TinkoffMode.fromString(null)).isEqualTo(TinkoffMode.PROD);
        assertThat(TinkoffMode.fromString("")).isEqualTo(TinkoffMode.PROD);
    }

    /**
     * Нормализация URL сохраняет адрес и отбрасывает завершающие слэши.
     */
    @Test
    void urlNormalizationKeepsAddressAsIs() {
        assertThat(TinkoffUrl.normalize("  https://example.com:8443/rest//  ", TinkoffProperties.URL_PROPERTY))
                .isEqualTo("https://example.com:8443/rest");
        assertThat(TinkoffUrl.normalize("https://example.com", TinkoffProperties.URL_PROPERTY))
                .isEqualTo("https://example.com");
        assertThat(TinkoffUrl.normalize("   ", TinkoffProperties.URL_PROPERTY)).isNull();
    }

    /**
     * Адрес gRPC формируется из хоста и порта URL; без порта используется 443.
     */
    @Test
    void authorityDerivation() {
        assertThat(TinkoffUrl.authority("https://example.com/rest", TinkoffProperties.URL_PROPERTY))
                .isEqualTo("example.com:443");
        assertThat(TinkoffUrl.authority("http://localhost:9000", TinkoffProperties.URL_PROPERTY))
                .isEqualTo("localhost:9000");
    }

    /**
     * Некорректные значения URL дают разные понятные сообщения.
     */
    @Test
    void urlValidationMessages() {
        assertThatThrownBy(() -> TinkoffUrl.normalize("example.com/rest", TinkoffProperties.URL_PROPERTY))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("missing scheme");

        assertThatThrownBy(() -> TinkoffUrl.normalize("grpc://example.com", TinkoffProperties.URL_PROPERTY))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must use scheme http or https");

        assertThatThrownBy(() -> TinkoffUrl.normalize("https://", TinkoffProperties.URL_PROPERTY))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must include host");
    }
}
