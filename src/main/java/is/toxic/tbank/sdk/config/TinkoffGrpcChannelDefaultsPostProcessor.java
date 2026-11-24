package is.toxic.tbank.sdk.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Устанавливает адрес gRPC-канала INVEST API по умолчанию, если он не задан явно.
 *
 * <p>Канал {@code t-bank} настраивается свойством Spring gRPC
 * {@code spring.grpc.client.channel.t-bank.target}. Чтобы вызовы шли по адресу выбранного режима
 * без ручной настройки, процессор добавляет это свойство со значением из
 * {@code platforms.t-bank.url} или {@code platforms.t-bank.mode}:
 * <ul>
 *   <li>{@code prod} — {@code static://invest-public-api.tinkoff.ru:443};</li>
 *   <li>{@code sandbox} — {@code static://sandbox-invest-public-api.tinkoff.ru:443};</li>
 *   <li>собственный URL — {@code static://host:port} из этого URL (порт из URL либо 443).</li>
 * </ul>
 *
 * <p>Приоритет источников (от высшего к низшему): явный
 * {@code spring.grpc.client.channel.t-bank.target}, затем {@code platforms.t-bank.url},
 * затем {@code platforms.t-bank.mode}, затем {@link TinkoffMode#PROD}.
 *
 * <p>Значение добавляется в источник свойств с наименьшим приоритетом, поэтому любое
 * пользовательское значение остаётся неизменным. Некорректный адрес здесь игнорируется
 * (об этом пишется {@code warn}): отчёт об ошибке формирует {@link TinkoffProperties#validate()}
 * при старте контекста.
 *
 * @see TinkoffMode
 * @see TinkoffProperties
 */
@Slf4j
public class TinkoffGrpcChannelDefaultsPostProcessor implements EnvironmentPostProcessor {

    /** Имя gRPC-канала, импортируемого автоконфигурациями SDK. */
    public static final String CHANNEL_NAME = "t-bank";

    /** Свойство Spring gRPC с целевым адресом канала. */
    public static final String CHANNEL_TARGET_PROPERTY = "spring.grpc.client.channel." + CHANNEL_NAME + ".target";

    /** Имя источника свойств со значениями по умолчанию (виден в актуаторе {@code /env}). */
    static final String PROPERTY_SOURCE_NAME = "tinkoffInvestApiDefaults";

    /**
     * Добавляет значение {@value #CHANNEL_TARGET_PROPERTY} на основе режима или собственного URL.
     *
     * @param environment окружение приложения
     * @param application приложение Spring Boot (не используется)
     */
    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        applyDefaults(environment);
    }

    /**
     * Выполняет установку значений по умолчанию.
     *
     * <p>Вызывается и из {@link #postProcessEnvironment}, и напрямую из тестов, потому что
     * {@code ApplicationContextRunner} не запускает процессоры окружения.
     *
     * @param environment окружение, в которое добавляются значения по умолчанию
     */
    public static void applyDefaults(ConfigurableEnvironment environment) {
        if (environment.containsProperty(CHANNEL_TARGET_PROPERTY)) {
            if (log.isDebugEnabled()) {
                log.debug("gRPC channel target is set explicitly, SDK defaults are not applied");
            }
            return;
        }
        String target = resolveTarget(environment);
        if (target == null) {
            return;
        }
        Map<String, Object> defaults = new LinkedHashMap<>();
        defaults.put(CHANNEL_TARGET_PROPERTY, target);
        // addLast — источник с наименьшим приоритетом: пользовательские свойства всегда переопределяют.
        environment.getPropertySources().addLast(new MapPropertySource(PROPERTY_SOURCE_NAME, defaults));
        if (log.isDebugEnabled()) {
            log.debug("Applying default gRPC channel target '{}' from property source '{}'",
                    target, PROPERTY_SOURCE_NAME);
        }
    }

    /**
     * Вычисляет целевой адрес канала по свойствам SDK.
     *
     * <p>Сначала учитывается {@value TinkoffProperties#URL_PROPERTY}: из него берётся
     * {@code host:port}. Если собственный URL не задан, адрес определяется по
     * {@value TinkoffProperties#MODE_PROPERTY}.
     *
     * @param environment окружение приложения
     * @return адрес вида {@code static://host:443} либо {@code null}, если URL некорректен
     */
    private static String resolveTarget(ConfigurableEnvironment environment) {
        String url = environment.getProperty(TinkoffProperties.URL_PROPERTY);
        if (!TinkoffUrl.isBlank(url)) {
            try {
                return "static://" + TinkoffUrl.authority(url, TinkoffProperties.URL_PROPERTY);
            } catch (IllegalArgumentException ex) {
                // Некорректный адрес разберёт TinkoffProperties.validate() с понятным сообщением.
                log.warn("Cannot derive gRPC channel target from {}: {}",
                        TinkoffProperties.URL_PROPERTY, ex.getMessage());
                return null;
            }
        }
        return TinkoffMode.fromString(modeValue(environment)).grpcTarget();
    }

    /**
     * Возвращает строковое значение режима из окружения.
     *
     * @param environment окружение приложения
     * @return значение {@value TinkoffProperties#MODE_PROPERTY} либо пустая строка,
     *         если свойство не задано
     */
    private static String modeValue(ConfigurableEnvironment environment) {
        String mode = environment.getProperty(TinkoffProperties.MODE_PROPERTY);
        return (mode != null) ? mode : "";
    }
}
