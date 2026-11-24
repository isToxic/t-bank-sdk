package is.toxic.tbank.sdk.resilience;

import jakarta.annotation.PostConstruct;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.Getter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Свойства resilience (rate limiter + circuit breaker) для сервисов TINKOFF INVEST API.
 *
 * <p>Корень свойств — {@value #PREFIX}. Настройки применяются к REST-контуру SDK:
 * каждый запрос оборачивается лимитером и circuit breaker'ом того сервиса, к которому
 * относится путь запроса (см. {@link ResilienceClientHttpRequestInterceptor}).
 *
 * <p>Mutable POJO с предзаполненными дефолтами: Spring Boot выполняет JavaBean-binding
 * и мутирует только те свойства, которые задал пользователь, поэтому каждое значение
 * переопределяется отдельно, а карты {@code services} и {@code path-mapping} мержатся
 * с дефолтными записями.
 *
 * <p>Константы {@code *_LIMIT_FOR_PERIOD} — публичные лимиты INVEST API (число запросов
 * в минуту) по сервисам; они служат значениями по умолчанию для
 * {@code services.<service>.rate-limiter.limit-for-period}.
 *
 * <p>Пример частичного перекрытия одного свойства:
 * <pre>{@code
 * platforms:
 *   t-bank:
 *     resilience:
 *       services:
 *         instruments:
 *           rate-limiter:
 *             limit-for-period: 200
 * }</pre>
 *
 * <p>Значения проверяются в {@link #validate()} на этапе старта приложения; сообщения
 * об ошибках содержат полный путь свойства.
 *
 * @see CircuitBreakerProperties
 * @see RateLimiterProperties
 * @see ServiceResilienceProperties
 * @see TinkoffResilience4jConfig
 */
@ConfigurationProperties(prefix = TinkoffResilienceProperties.PREFIX)
@Validated
public class TinkoffResilienceProperties {

    /** Префикс свойств resilience в конфигурации приложения. */
    public static final String PREFIX = "platforms.t-bank.resilience";

    /** Лимит INVEST API для сервиса {@code instruments}: 100 запросов в минуту. */
    public static final int INSTRUMENTS_LIMIT_FOR_PERIOD = 100;

    /** Лимит INVEST API для сервиса {@code users}: 50 запросов в минуту. */
    public static final int USERS_LIMIT_FOR_PERIOD = 50;

    /** Лимит INVEST API для сервиса {@code operations}: 100 запросов в минуту. */
    public static final int OPERATIONS_LIMIT_FOR_PERIOD = 100;

    /** Лимит INVEST API для сервиса {@code marketdata}: 150 запросов в минуту. */
    public static final int MARKETDATA_LIMIT_FOR_PERIOD = 150;

    /** Лимит INVEST API для сервиса {@code stoporders}: 25 запросов в минуту. */
    public static final int STOPORDERS_LIMIT_FOR_PERIOD = 25;

    /** Лимит INVEST API для сервиса {@code sandbox}: 100 запросов в минуту. */
    public static final int SANDBOX_LIMIT_FOR_PERIOD = 100;

    /** Лимит INVEST API для сервиса {@code orders}: 50 запросов в минуту. */
    public static final int ORDERS_LIMIT_FOR_PERIOD = 50;

    /** Лимит INVEST API для сервиса {@code signal}: 50 запросов в минуту. */
    public static final int SIGNAL_LIMIT_FOR_PERIOD = 50;

    /**
     * Дефолтные настройки resilience для каждого сервиса TINKOFF INVEST API.
     *
     * <p>Неизменяемая карта: экземпляры настроек при инициализации копируются, поэтому
     * изменение настроек одного сервиса не влияет на эту карту.
     */
    public static final Map<String, ServiceResilienceProperties> DEFAULT_SERVICES = createDefaults();

    /**
     * Дефолтное сопоставление префикса пути REST-запроса с именем сервиса.
     *
     * <p>Неизменяемая карта; используется как основа для {@code path-mapping} и как
     * источник значений при мерже пользовательских записей.
     */
    public static final Map<String, String> DEFAULT_PATH_MAPPING = createPathMapping();

    /**
     * Настройки resilience по сервисам.
     *
     * <p>Карта всегда содержит дефолтные записи; пользовательские значения дополняют
     * или заменяют записи по соответствующим ключам (см. {@link #setServices(Map)}).
     */
    @Getter
    private Map<String, ServiceResilienceProperties> services = copyOfDefaultServices();

    /**
     * Сопоставление префикса пути запроса с именем сервиса.
     *
     * <p>Карта всегда содержит дефолтные префиксы; пользовательские записи дополняют
     * их (см. {@link #setPathMapping(Map)}).
     */
    @Getter
    private Map<String, String> pathMapping = new LinkedHashMap<>(DEFAULT_PATH_MAPPING);

    /**
     * Создаёт дефолтные настройки сервисов: лимит из констант {@code *_LIMIT_FOR_PERIOD},
     * остальные значения — дефолтные для {@link RateLimiterProperties} и
     * {@link CircuitBreakerProperties}.
     *
     * @return неизменяемая карта «имя сервиса → настройки» в фиксированном порядке
     */
    private static Map<String, ServiceResilienceProperties> createDefaults() {
        Map<String, ServiceResilienceProperties> map = new LinkedHashMap<>();
        map.put("instruments", ServiceResilienceProperties.withLimitForPeriod(INSTRUMENTS_LIMIT_FOR_PERIOD));
        map.put("users", ServiceResilienceProperties.withLimitForPeriod(USERS_LIMIT_FOR_PERIOD));
        map.put("operations", ServiceResilienceProperties.withLimitForPeriod(OPERATIONS_LIMIT_FOR_PERIOD));
        map.put("marketdata", ServiceResilienceProperties.withLimitForPeriod(MARKETDATA_LIMIT_FOR_PERIOD));
        map.put("stoporders", ServiceResilienceProperties.withLimitForPeriod(STOPORDERS_LIMIT_FOR_PERIOD));
        map.put("sandbox", ServiceResilienceProperties.withLimitForPeriod(SANDBOX_LIMIT_FOR_PERIOD));
        map.put("orders", ServiceResilienceProperties.withLimitForPeriod(ORDERS_LIMIT_FOR_PERIOD));
        map.put("signal", ServiceResilienceProperties.withLimitForPeriod(SIGNAL_LIMIT_FOR_PERIOD));
        return Map.copyOf(map);
    }

    /**
     * Создаёт дефолтное сопоставление префиксов путей REST-запросов с именами сервисов.
     *
     * @return неизменяемая карта «префикс пути → имя сервиса»
     */
    private static Map<String, String> createPathMapping() {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("/instruments", "instruments");
        map.put("/marketdata", "marketdata");
        map.put("/operations", "operations");
        map.put("/orders", "orders");
        map.put("/sandbox", "sandbox");
        map.put("/users", "users");
        map.put("/stoporders", "stoporders");
        map.put("/signal", "signal");
        return Map.copyOf(map);
    }

    /**
     * Создаёт изменяемую глубокую копию дефолтных настроек сервисов.
     *
     * @return копия, безопасная для мутации при JavaBean-binding
     */
    private static Map<String, ServiceResilienceProperties> copyOfDefaultServices() {
        Map<String, ServiceResilienceProperties> copy = new LinkedHashMap<>();
        DEFAULT_SERVICES.forEach((name, value) -> copy.put(name, value.copy()));
        return copy;
    }

    /**
     * Дополняет дефолтные настройки: переданные значения заменяют записи только
     * по своим ключам, остальные сервисы сохраняются.
     */
    public void setServices(Map<String, ServiceResilienceProperties> services) {
        Map<String, ServiceResilienceProperties> merged = copyOfDefaultServices();
        if (services != null) {
            services.forEach((name, value) -> {
                if (name != null && value != null) {
                    merged.put(name, value.copy());
                }
            });
        }
        this.services = merged;
    }

    /**
     * Дополняет дефолтное сопоставление путей: переданные записи заменяют записи
     * только по своим ключам, остальные префиксы сохраняются.
     */
    public void setPathMapping(Map<String, String> pathMapping) {
        Map<String, String> merged = new LinkedHashMap<>(DEFAULT_PATH_MAPPING);
        if (pathMapping != null) {
            pathMapping.forEach((prefix, service) -> {
                if (prefix != null && service != null) {
                    merged.put(prefix, service);
                }
            });
        }
        this.pathMapping = merged;
    }

    /**
     * Проверяет корректность всех настроек resilience.
     *
     * <p>Fallback-валидация: работает даже без {@code jakarta.validation} в classpath.
     * Проверяются лимитер (лимит, период обновления, ожидание) и circuit breaker
     * (порог неудач, минимальное число вызовов, время ожидания, размер окна) каждого
     * сервиса. Сообщения содержат полный путь свойства для быстрого поиска причины.
     *
     * @throws IllegalArgumentException если значение вне допустимого диапазона
     */
    @PostConstruct
    public void validate() {
        services.forEach((service, properties) -> {
            String base = PREFIX + ".services." + service;
            RateLimiterProperties rateLimiter = properties.getRateLimiter();
            CircuitBreakerProperties circuitBreaker = properties.getCircuitBreaker();
            requirePositive(base + ".rate-limiter.limit-for-period", rateLimiter.getLimitForPeriod());
            requirePositive(base + ".rate-limiter.limit-refresh-period-minutes", rateLimiter.getLimitRefreshPeriodMinutes());
            requirePositive(base + ".rate-limiter.timeout-seconds", rateLimiter.getTimeoutSeconds());
            requireRatio(base + ".circuit-breaker.failure-rate-threshold", circuitBreaker.getFailureRateThreshold());
            requirePositive(base + ".circuit-breaker.minimum-number-of-calls", circuitBreaker.getMinimumNumberOfCalls());
            requirePositive(base + ".circuit-breaker.wait-duration-in-seconds", circuitBreaker.getWaitDurationInSeconds());
            requirePositive(base + ".circuit-breaker.sliding-window-size", circuitBreaker.getSlidingWindowSize());
        });
    }

    /**
     * Проверяет, что значение положительное.
     *
     * @param propertyPath полный путь свойства в конфигурации — используется в сообщении
     * @param value        проверяемое значение
     * @throws IllegalArgumentException если значение меньше или равно {@code 0}
     */
    private static void requirePositive(String propertyPath, int value) {
        if (value <= 0) {
            throw new IllegalArgumentException(
                    propertyPath + " must be positive, but was " + value);
        }
    }

    /**
     * Проверяет, что значение попадает в диапазон {@code (0, 100]}.
     *
     * @param propertyPath полный путь свойства в конфигурации — используется в сообщении
     * @param value        проверяемое значение (доля в процентах)
     * @throws IllegalArgumentException если значение вне диапазона
     */
    private static void requireRatio(String propertyPath, float value) {
        if (!(value > 0f && value <= 100f)) {
            throw new IllegalArgumentException(
                    propertyPath + " must be in range (0, 100], but was " + value);
        }
    }
}
