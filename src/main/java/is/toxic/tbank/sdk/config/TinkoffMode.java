package is.toxic.tbank.sdk.config;

import java.util.Arrays;
import java.util.Locale;
import java.util.StringJoiner;

/**
 * Режим работы сервиса TINKOFF INVEST API.
 *
 * <p>Режим определяет адрес сервиса, используемый по умолчанию для обоих транспортов SDK:
 * <ul>
 *   <li>REST-клиент — базовый URL {@link #restBaseUrl()};</li>
 *   <li>gRPC-клиент — канал {@link #grpcTarget()} с адресом {@code host:443}.</li>
 * </ul>
 *
 * <p>Значение выбирается свойством {@code platforms.t-bank.mode} (см. {@link TinkoffProperties})
 * и может быть переопределено явным адресом. Адрес из режима используется только тогда, когда
 * собственный URL не задан пользователем.
 *
 * <p>Имена режимов при связывании свойств нечувствительны к регистру: {@code prod}, {@code PROD}
 * и {@code Sandbox} допустимы.
 *
 * @see TinkoffProperties
 */
public enum TinkoffMode {

    /** Боевой контур: {@code invest-public-api.tinkoff.ru:443}. */
    PROD("invest-public-api.tinkoff.ru", "https://invest-public-api.tinkoff.ru/rest"),

    /** Тестовый контур (песочница): {@code sandbox-invest-public-api.tinkoff.ru:443}. */
    SANDBOX("sandbox-invest-public-api.tinkoff.ru", "https://sandbox-invest-public-api.tinkoff.ru/rest");

    /** Порт TLS, к которому обращаются оба контура INVEST API. */
    public static final int DEFAULT_PORT = 443;

    /** DNS-имя хоста контура без схемы и порта. */
    private final String host;

    /** Базовый REST-адрес контура (со схемой и путём {@code /rest}). */
    private final String restBaseUrl;

    TinkoffMode(String host, String restBaseUrl) {
        this.host = host;
        this.restBaseUrl = restBaseUrl;
    }

    /**
     * Имя хоста сервиса для данного режима без порта.
     *
     * @return имя хоста, например {@code invest-public-api.tinkoff.ru}
     */
    public String host() {
        return host;
    }

    /**
     * Порт сервиса для данного режима.
     *
     * @return порт {@value #DEFAULT_PORT}
     */
    public int port() {
        return DEFAULT_PORT;
    }

    /**
     * Адрес {@code host:port} для данного режима (форма, принятая в gRPC-конфигурации).
     *
     * @return адрес вида {@code invest-public-api.tinkoff.ru:443}
     */
    public String authority() {
        return host + ":" + DEFAULT_PORT;
    }

    /**
     * Базовый URL REST-эндпоинта для данного режима.
     *
     * @return абсолютный URL вида {@code https://invest-public-api.tinkoff.ru/rest}
     */
    public String restBaseUrl() {
        return restBaseUrl;
    }

    /**
     * Значение целевого адреса gRPC-канала для данного режима.
     *
     * <p>Используется как значение по умолчанию свойства
     * {@code spring.grpc.client.channel.t-bank.target}.
     *
     * @return target вида {@code static://invest-public-api.tinkoff.ru:443}
     */
    public String grpcTarget() {
        return "static://" + authority();
    }

    /**
     * Разбирает строковое представление режима.
     *
     * <p>Пустое или {@code null} значение трактуется как {@link #PROD} — это значение по умолчанию
     * для SDK. Нечувствительно к регистру.
     *
     * @param value строковое значение режима; может быть {@code null} или пустым
     * @return разобранный режим, при пустом значении — {@link #PROD}
     * @throws IllegalArgumentException если значение не совпадает ни с одним из режимов
     */
    public static TinkoffMode fromString(String value) {
        if (value == null || value.isBlank()) {
            return PROD;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        for (TinkoffMode mode : values()) {
            if (mode.name().equals(normalized)) {
                return mode;
            }
        }
        throw new IllegalArgumentException(
                TinkoffProperties.MODE_PROPERTY + " must be one of [" + allowedValues() + "], but was '" + value.trim() + "'");
    }

    /**
     * Список допустимых значений режима в нижнем регистре — используется в сообщениях об ошибках.
     *
     * @return строка вида {@code prod, sandbox}
     */
    public static String allowedValues() {
        StringJoiner joiner = new StringJoiner(", ");
        Arrays.stream(values()).forEach(mode -> joiner.add(mode.name().toLowerCase(Locale.ROOT)));
        return joiner.toString();
    }
}
