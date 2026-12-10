package is.toxic.tbank.sdk.config;

import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Корневые свойства подключения к TINKOFF INVEST API.
 *
 * <p>Свойства переопределяются поштучно: достаточно задать только {@code platforms.t-bank.token},
 * остальные значения останутся дефолтными.
 *
 * <p>Адрес сервиса задаётся одним из двух свойств и больше не зависит от единственного
 * жёстко зафиксированного значения:
 * <ul>
 *   <li>{@code platforms.t-bank.mode} — режим {@code prod} (по умолчанию) или {@code sandbox};
 *       адрес берётся из {@link TinkoffMode};</li>
 *   <li>{@code platforms.t-bank.url} — собственный адрес, который применяется ровно в том виде,
 *       в котором задан (с точностью до отбрасывания пробелов и завершающих слэшей).</li>
 * </ul>
 *
 * <p>Приоритет источников адреса (от высшего к низшему):
 * <ol>
 *   <li>явный gRPC-target {@code spring.grpc.client.channel.t-bank.target} — только для gRPC-канала;</li>
 *   <li>собственный {@code platforms.t-bank.url} — задаёт адрес и для REST, и для gRPC;</li>
 *   <li>{@code platforms.t-bank.mode} — готовый адрес боевого или тестового контура;</li>
 *   <li>значение по умолчанию — {@link TinkoffMode#PROD}.</li>
 * </ol>
 *
 * <p>Экземпляр создаётся Spring конструктором без аргументов со значениями по умолчанию
 * (режим {@link TinkoffMode#PROD}). Адрес можно задать не только конфигурацией, но и
 * программно: через конструктор {@link #TinkoffProperties(String, String)},
 * {@link #TinkoffProperties(TinkoffMode, String)}, сеттеры или
 * {@link Builder fluent builder} ({@link #builder()}).
 *
 * <p>{@code token} обязателен: приложение стартует только при непустом значении
 * (fail-fast в {@link #validate()}), чтобы ошибка конфигурации не проявлялась
 * при первом запросе к API. Некорректный адрес также обнаруживается на старте.
 *
 * @see TinkoffMode
 * @see TinkoffUrl
 */
@ConfigurationProperties(prefix = TinkoffProperties.PREFIX)
@NoArgsConstructor
public class TinkoffProperties {

    /** Префикс свойств SDK в конфигурации приложения. */
    public static final String PREFIX = "platforms.t-bank";

    /** Полное имя свойства с токеном INVEST API. */
    public static final String TOKEN_PROPERTY = PREFIX + ".token";

    /**
     * Полное имя свойства с собственным адресом REST-эндпоинта.
     *
     * <p>Если свойство не задано или пустое, адрес определяется режимом
     * ({@value #MODE_PROPERTY}).
     */
    public static final String URL_PROPERTY = PREFIX + ".url";

    /**
     * Полное имя свойства с режимом обращения к API.
     *
     * <p>Допустимые значения — {@code prod} и {@code sandbox}
     * (см. {@link TinkoffMode#fromString(String)}).
     */
    public static final String MODE_PROPERTY = PREFIX + ".mode";

    /**
     * Боевой REST-эндпоинт TINKOFF INVEST API.
     *
     * <p>Сохранён для обратной совместимости: эквивалент {@link TinkoffMode#PROD}.
     *
     * @deprecated use {@link TinkoffMode#PROD} and {@link TinkoffMode#restBaseUrl()}
     */
    @Deprecated(forRemoval = false)
    public static final String DEFAULT_URL = TinkoffMode.PROD.restBaseUrl();

    /**
     * Собственный адрес сервиса, заданный конфигурацией или конструктором.
     *
     * <p>Значение сохраняется как есть; нормализация и валидация выполняются при чтении
     * ({@link #getUrl()}) и при старте ({@link #validate()}). Пустое значение откатывает
     * клиента на адрес режима, а {@code null} означает «адрес не задан, использовать режим».
     */
    @Setter
    private String url;

    /**
     * Режим работы сервиса; по умолчанию {@link TinkoffMode#PROD}.
     *
     * <p>Равен {@code null}, только если значение было явно очищено; фактическое значение
     * режима всегда возвращает {@link #resolvedMode()}.
     */
    @Getter
    private TinkoffMode mode = TinkoffMode.PROD;

    /**
     * Bearer-токен INVEST API. Непустое значение обязательно для старта приложения;
     * в лог и {@link #toString()} токен не попадает.
     */
    @Getter
    @Setter
    private String token;

    /**
     * Настройки gRPC-составляющей SDK: {@code platforms.t-bank.grpc.*}.
     */
    @Getter
    @Setter
    private Grpc grpc = new Grpc();

    /**
     * Создаёт свойства с собственным адресом сервиса.
     *
     * <p>Значение {@code url} применяется как есть (см. {@link TinkoffUrl}); пустое значение
     * означает «использовать адрес режима {@link TinkoffMode#PROD}».
     *
     * @param url   собственный адрес сервиса; может быть {@code null} или пустым
     * @param token Bearer-токен INVEST API
     */
    public TinkoffProperties(String url, String token) {
        this.url = url;
        this.token = token;
    }

    /**
     * Создаёт свойства с выбором режима без задания собственного адреса.
     *
     * @param mode  режим работы сервиса; {@code null} трактуется как {@link TinkoffMode#PROD}
     * @param token Bearer-токен INVEST API
     */
    public TinkoffProperties(TinkoffMode mode, String token) {
        this.mode = (mode != null) ? mode : TinkoffMode.PROD;
        this.token = token;
    }

    /**
     * Создаёт builder для пошаговой сборки свойств.
     *
     * @return новый builder со значениями по умолчанию
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Фактически используемый базовый URL REST-клиента.
     *
     * <p>Возвращает собственный адрес после нормализации, а если он не задан — адрес режима
     * (см. {@link #resolvedMode()}). Метод никогда не возвращает {@code null}.
     *
     * @return абсолютный URL без завершающего слэша
     * @throws IllegalArgumentException если собственный адрес задан, но неполный или некорректный
     */
    public String getUrl() {
        return resolveUrl();
    }

    /**
     * Возвращает адрес сервиса так, как он задан пользователем, без нормализации.
     *
     * @return исходное значение {@code platforms.t-bank.url} или {@code null}, если адрес не задан
     */
    public String getConfiguredUrl() {
        return url;
    }

    /**
     * Указывает, задан ли собственный адрес сервиса.
     *
     * @return {@code true}, если {@code platforms.t-bank.url} содержит непустое значение
     */
    public boolean isUrlConfigured() {
        return !TinkoffUrl.isBlank(url);
    }

    /**
     * Возвращает режим работы сервиса с подстановкой значения по умолчанию.
     *
     * @return значение поля {@code mode}, если оно задано, иначе {@link TinkoffMode#PROD}
     */
    public TinkoffMode resolvedMode() {
        return (mode != null) ? mode : TinkoffMode.PROD;
    }

    /**
     * Задаёт режим работы сервиса.
     *
     * @param mode режим {@code prod} или {@code sandbox}; {@code null} трактуется как {@link TinkoffMode#PROD}
     */
    public void setMode(TinkoffMode mode) {
        this.mode = (mode != null) ? mode : TinkoffMode.PROD;
    }

    /**
     * Фактически используемый адрес gRPC-канала вида {@code host:port}.
     *
     * <p>Порт берётся из собственного URL, если он указан, иначе — {@value TinkoffMode#DEFAULT_PORT}.
     * Если собственный адрес не задан, адрес берётся из режима:
     * {@code invest-public-api.tinkoff.ru:443} для {@link TinkoffMode#PROD} и
     * {@code sandbox-invest-public-api.tinkoff.ru:443} для {@link TinkoffMode#SANDBOX}.
     *
     * @return адрес вида {@code host:443}
     * @throws IllegalArgumentException если собственный адрес задан, но неполный или некорректный
     */
    public String grpcAuthority() {
        return TinkoffUrl.authority(resolveUrl(), URL_PROPERTY);
    }

    /**
     * Fallback-валидация: работает даже без {@code jakarta.validation} в classpath.
     *
     * <p>Проверяет обязательность токена и корректность адреса, чтобы некорректная конфигурация
     * приводила к ошибке старта, а не к ошибке первого запроса. Сообщения содержат полный путь
     * свойства для быстрого поиска причины.
     *
     * @throws IllegalArgumentException если токен пуст или адрес неполный/некорректный
     */
    @PostConstruct
    public void validate() {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException(
                    TOKEN_PROPERTY + " must be configured (non-blank)");
        }
        if (mode == null) {
            mode = TinkoffMode.PROD;
        }
        // Нормализует адрес и выбрасывает понятную ошибку при пустом, неполном или неверном значении.
        resolveUrl();
    }

    /**
     * Строковое представление для логов; токен маскируется, чтобы не попадать в логи.
     *
     * @return описание вида {@code TinkoffProperties(mode=PROD, url=..., token=***masked***)}
     */
    @Override
    public String toString() {
        return "TinkoffProperties(mode=" + resolvedMode()
                + ", url=" + (isUrlConfigured() ? "configured" : "default")
                + ", token=" + (TinkoffUrl.isBlank(token) ? "unset" : "***") + ")";
    }

    /**
     * Вычисляет эффективный адрес REST-эндпоинта: нормализованный пользовательский
     * {@code url}, либо адрес режима, если {@code url} не задан.
     *
     * @return абсолютный адрес без завершающих слэшей
     * @throws IllegalArgumentException если {@code url} задан некорректно
     */
    private String resolveUrl() {
        String normalized = TinkoffUrl.normalize(url, URL_PROPERTY);
        return (normalized != null) ? normalized : resolvedMode().restBaseUrl();
    }

    /**
     * Вложенные свойства gRPC-транспорта: {@code platforms.t-bank.grpc.*}.
     */
    public static class Grpc {

        /**
         * Добавлять ли Bearer-заголовок ко всем gRPC-вызовам SDK. Значение по умолчанию —
         * {@code true}: интерцептор {@code TinkoffAuthorizationInterceptor} настраивается
         * автоматически. Значение {@code false} отключает его, если авторизацию gRPC берёт
         * на себя приложение (собственный интерцептор или {@code CallCredentials}).
         */
        @Getter
        @Setter
        private boolean authEnabled = true;
    }

    /**
     * Fluent builder для {@link TinkoffProperties}.
     *
     * <p>Позволяет задать адрес сервиса программно, не полагаясь на конфигурацию:
     * {@code TinkoffProperties.builder().mode(TinkoffMode.SANDBOX).token("t").build()}.
     * Метод {@link #build()} выполняет валидацию, поэтому builder ведёт себя так же, как
     * связывание свойств при старте приложения.
     */
    public static final class Builder {

        /** Экземпляр, который наполняется вызовами builder'а и возвращает {@link #build()}. */
        private final TinkoffProperties properties = new TinkoffProperties();

        /**
         * Создаёт пустой builder. Экземпляры создаются только через
         * {@link TinkoffProperties#builder()}.
         */
        private Builder() {
        }

        /**
         * Задаёт собственный адрес сервиса.
         *
         * @param url абсолютный URL {@code http}/{@code https}; пустое значение означает «использовать режим»
         * @return этот builder
         */
        public Builder url(String url) {
            properties.setUrl(url);
            return this;
        }

        /**
         * Задаёт режим работы сервиса.
         *
         * @param mode режим {@code prod} или {@code sandbox}
         * @return этот builder
         */
        public Builder mode(TinkoffMode mode) {
            properties.setMode(mode);
            return this;
        }

        /**
         * Задаёт режим работы сервиса строкой (не чувствительной к регистру).
         *
         * @param mode значение {@code prod} или {@code sandbox}; пустое значение означает {@code prod}
         * @return этот builder
         * @throws IllegalArgumentException если значение не совпадает ни с одним из режимов
         */
        public Builder mode(String mode) {
            properties.setMode(TinkoffMode.fromString(mode));
            return this;
        }

        /**
         * Задаёт Bearer-токен INVEST API.
         *
         * @param token Bearer-токен
         * @return этот builder
         */
        public Builder token(String token) {
            properties.setToken(token);
            return this;
        }

        /**
         * Собирает свойства и выполняет валидацию.
         *
         * @return готовые {@link TinkoffProperties}
         * @throws IllegalArgumentException если токен пуст или адрес неполный/некорректный
         */
        public TinkoffProperties build() {
            properties.validate();
            return properties;
        }
    }
}
