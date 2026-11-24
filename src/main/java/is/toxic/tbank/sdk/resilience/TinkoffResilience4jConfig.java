package is.toxic.tbank.sdk.resilience;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import io.github.resilience4j.ratelimiter.RateLimiterRegistry;
import java.time.Duration;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * Автоконфигурация resilience-компонентов SDK: circuit breaker'ов и rate limiter'ов
 * для сервисов TINKOFF INVEST API.
 *
 * <p>Создаёт реестры Resilience4j, типизированные контейнеры
 * {@link TinkoffCircuitBreakers} и {@link TinkoffRateLimiters}, а также
 * {@link ResilienceClientHttpRequestInterceptor}, который подключается к
 * {@code RestClient} в {@code TinkoffRestClientConfig}.
 *
 * <p>Для каждого сервиса из карты {@code services} свойств
 * {@link TinkoffResilienceProperties} создаётся отдельный экземпляр с его
 * собственной конфигурацией; ключ реестра —
 * {@code tinkoff-<service>} (см. {@link #registryKey(String)}), поэтому экземпляры
 * SDK не пересекаются с компонентами самого приложения.
 *
 * <p>Автоконфигурация регистрируется через
 * {@code META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports}
 * и включается без дополнительных условий. Отключить её можно свойством
 * {@code spring.autoconfigure.exclude} — в этом случае {@code RestClient} строится без
 * resilience-слоя (см. {@code TinkoffRestClientConfig}).
 *
 * <p>Метрики этих компонентов экспортирует {@link TinkoffResilienceMetricsAutoConfiguration},
 * которая как раз условна и требует Micrometer в classpath.
 *
 * @see TinkoffResilienceProperties
 * @see TinkoffResilienceMetricsAutoConfiguration
 * @see ResilienceClientHttpRequestInterceptor
 */
@Slf4j
@AutoConfiguration
@EnableConfigurationProperties(TinkoffResilienceProperties.class)
@RequiredArgsConstructor
public class TinkoffResilience4jConfig {

    /** Префикс ключей реестра, отделяющий экземпляры SDK от экземпляров приложения. */
    static final String REGISTRY_KEY_PREFIX = "tinkoff-";

    /**
     * Свойства {@code platforms.t-bank.resilience}, из которых строятся экземпляры
     * resilience: со значениями по умолчанию и уже выполненной валидацией.
     */
    private final TinkoffResilienceProperties props;

    /**
     * Ключ реестра circuit breaker'а или rate limiter'а для сервиса.
     *
     * <p>Единый источник формата ключа для создания и поиска экземпляров:
     * {@code tinkoff-<service>}, например {@code tinkoff-instruments}.
     *
     * @param service имя сервиса из {@code platforms.t-bank.resilience.services}
     * @return ключ экземпляра в реестре Resilience4j
     */
    static String registryKey(String service) {
        return REGISTRY_KEY_PREFIX + service;
    }

    /**
     * Создаёт реестр circuit breaker'ов: по одному экземпляру на каждый
     * настроенный сервис с его параметрами из {@code platforms.t-bank.resilience}.
     *
     * @return {@link CircuitBreakerRegistry} с экземплярами, ключи которых —
     *         {@link #registryKey(String)}
     */
    @Bean
    public CircuitBreakerRegistry circuitBreakerRegistry() {
        CircuitBreakerRegistry registry = CircuitBreakerRegistry.ofDefaults();
        props.getServices().forEach((service, properties) -> {
            CircuitBreakerConfig config = toCircuitBreakerConfig(properties);
            registry.circuitBreaker(registryKey(service), config);
            if (log.isDebugEnabled()) {
                log.debug("Configured circuit breaker '{}' for service '{}': failureRateThreshold={}%, "
                                + "minimumNumberOfCalls={}, slidingWindowSize={}, waitDurationInSeconds={}",
                        registryKey(service), service, config.getFailureRateThreshold(),
                        config.getMinimumNumberOfCalls(), config.getSlidingWindowSize(),
                        properties.getCircuitBreaker().getWaitDurationInSeconds());
            }
        });
        log.info("Registered {} TINKOFF INVEST API circuit breakers: {}",
                props.getServices().size(), props.getServices().keySet());
        return registry;
    }

    /**
     * Создаёт реестр rate limiter'ов: по одному экземпляру на каждый настроенный
     * сервис с его параметрами из {@code platforms.t-bank.resilience}.
     *
     * @return {@link RateLimiterRegistry} с экземплярами, ключи которых —
     *         {@link #registryKey(String)}
     */
    @Bean
    public RateLimiterRegistry rateLimiterRegistry() {
        RateLimiterRegistry registry = RateLimiterRegistry.ofDefaults();
        props.getServices().forEach((service, properties) -> {
            RateLimiterConfig config = toRateLimiterConfig(properties);
            registry.rateLimiter(registryKey(service), config);
            if (log.isDebugEnabled()) {
                log.debug("Configured rate limiter '{}' for service '{}': limitForPeriod={} per {}, timeoutDuration={}",
                        registryKey(service), service, config.getLimitForPeriod(),
                        config.getLimitRefreshPeriod(), config.getTimeoutDuration());
            }
        });
        log.info("Registered {} TINKOFF INVEST API rate limiters: {}",
                props.getServices().size(), props.getServices().keySet());
        return registry;
    }

    /**
     * Создаёт контейнер circuit breaker'ов, доступный приложению по именам сервисов.
     *
     * @param registry реестр, созданный {@link #circuitBreakerRegistry()}
     * @return {@link TinkoffCircuitBreakers} с экземплярами всех настроенных сервисов
     */
    @Bean
    public TinkoffCircuitBreakers tinkoffCircuitBreakers(CircuitBreakerRegistry registry) {
        Map<String, CircuitBreaker> map = new LinkedHashMap<>();
        for (String name : props.getServices().keySet()) {
            map.put(name, registry.circuitBreaker(registryKey(name)));
        }
        return new TinkoffCircuitBreakers(map);
    }

    /**
     * Создаёт контейнер rate limiter'ов, доступный приложению по именам сервисов.
     *
     * @param registry реестр, созданный {@link #rateLimiterRegistry()}
     * @return {@link TinkoffRateLimiters} с экземплярами всех настроенных сервисов
     */
    @Bean
    public TinkoffRateLimiters tinkoffRateLimiters(RateLimiterRegistry registry) {
        Map<String, RateLimiter> map = new LinkedHashMap<>();
        for (String name : props.getServices().keySet()) {
            map.put(name, registry.rateLimiter(registryKey(name)));
        }
        return new TinkoffRateLimiters(map);
    }

    /**
     * Создаёт перехватчик, применяющий resilience-компоненты к REST-запросам SDK.
     *
     * <p>Отображение путей сортируется по убыванию длины префикса, чтобы более
     * специфичный путь имел приоритет над более общим.
     *
     * @param circuitBreakers контейнер circuit breaker'ов по именам сервисов
     * @param rateLimiters    контейнер rate limiter'ов по именам сервисов
     * @return {@link ResilienceClientHttpRequestInterceptor} для {@code RestClient}
     */
    @Bean
    public ResilienceClientHttpRequestInterceptor tinkoffResilienceInterceptor(
            TinkoffCircuitBreakers circuitBreakers,
            TinkoffRateLimiters rateLimiters) {
        List<Map.Entry<String, String>> pathMapping = sortPathMapping(props.getPathMapping());
        if (pathMapping.isEmpty()) {
            log.warn("No 'platforms.t-bank.resilience.path-mapping' entries are configured: "
                    + "SDK REST requests run without rate limiting and circuit breaking");
        } else if (log.isDebugEnabled()) {
            log.debug("REST path mapping in priority order: {}", pathMapping.stream()
                    .map(entry -> entry.getKey() + " -> " + entry.getValue())
                    .collect(Collectors.joining(", ")));
        }
        return new ResilienceClientHttpRequestInterceptor(circuitBreakers, rateLimiters, pathMapping);
    }

    /**
     * Преобразует свойства circuit breaker'а сервиса в конфигурацию Resilience4j.
     *
     * @param properties свойства конкретного сервиса
     * @return {@link CircuitBreakerConfig} со значениями из свойств
     */
    static CircuitBreakerConfig toCircuitBreakerConfig(ServiceResilienceProperties properties) {
        CircuitBreakerProperties circuitBreaker = properties.getCircuitBreaker();
        return CircuitBreakerConfig.custom()
                .failureRateThreshold(circuitBreaker.getFailureRateThreshold())
                .minimumNumberOfCalls(circuitBreaker.getMinimumNumberOfCalls())
                .waitDurationInOpenState(Duration.ofSeconds(circuitBreaker.getWaitDurationInSeconds()))
                .slidingWindowSize(circuitBreaker.getSlidingWindowSize())
                .build();
    }

    /**
     * Преобразует свойства rate limiter'а сервиса в конфигурацию Resilience4j.
     *
     * @param properties свойства конкретного сервиса
     * @return {@link RateLimiterConfig} со значениями из свойств
     */
    static RateLimiterConfig toRateLimiterConfig(ServiceResilienceProperties properties) {
        RateLimiterProperties rateLimiter = properties.getRateLimiter();
        return RateLimiterConfig.custom()
                .limitRefreshPeriod(Duration.ofMinutes(rateLimiter.getLimitRefreshPeriodMinutes()))
                .limitForPeriod(rateLimiter.getLimitForPeriod())
                .timeoutDuration(Duration.ofSeconds(rateLimiter.getTimeoutSeconds()))
                .build();
    }

    /**
     * Сортирует отображение «префикс пути → имя сервиса» по убыванию длины префикса,
     * а при равной длине — по имени ключа.
     *
     * <p>Такой порядок гарантирует, что при поиске сервиса более специфичный префикс
     * ({@code /tinkoff/invest/orders}) проверяется раньше общего
     * ({@code /tinkoff/invest}).
     *
     * @param pathMapping исходное отображение; может быть {@code null} или пустым
     * @return список записей в порядке приоритета; пустой список, если отображение не задано
     */
    static List<Map.Entry<String, String>> sortPathMapping(Map<String, String> pathMapping) {
        if (pathMapping == null || pathMapping.isEmpty()) {
            return List.of();
        }
        return pathMapping.entrySet().stream()
                .sorted(Comparator.<Map.Entry<String, String>, Integer>comparing(
                                e -> e.getKey() == null ? 0 : e.getKey().length(), Comparator.reverseOrder())
                        .thenComparing(Map.Entry::getKey))
                .collect(Collectors.toList());
    }
}
