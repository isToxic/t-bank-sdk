package is.toxic.tbank.sdk.resilience;

import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.micrometer.tagged.TaggedCircuitBreakerMetrics;
import io.github.resilience4j.micrometer.tagged.TaggedRateLimiterMetrics;
import io.github.resilience4j.ratelimiter.RateLimiterRegistry;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;

/**
 * Экспорт метрик resilience-компонентов SDK в Micrometer.
 *
 * <p>Бины объявлены как {@link MeterBinder}: Spring Boot
 * ({@code MetricsAutoConfiguration}) сам привяжет их к {@code MeterRegistry},
 * если он есть в контексте. SDK не требует actuator — приложение подключает
 * {@code spring-boot-starter-actuator} самостоятельно.
 *
 * <p>Метрики получают тег {@code name} со значением {@code tinkoff-<service>}
 * (см. {@link TinkoffResilience4jConfig#registryKey(String)}).
 */
@AutoConfiguration(after = TinkoffResilience4jConfig.class)
@ConditionalOnClass(MeterRegistry.class)
@ConditionalOnBean({CircuitBreakerRegistry.class, RateLimiterRegistry.class})
public class TinkoffResilienceMetricsAutoConfiguration {

    /**
     * Создаёт привязку метрик circuit breaker'ов SDK к Micrometer.
     *
     * @param circuitBreakerRegistry реестр, созданный {@link TinkoffResilience4jConfig#circuitBreakerRegistry()}
     * @return {@link MeterBinder}, регистрирующий метрики вида
     *         {@code resilience4j.circuitbreaker.*} с тегом {@code name=tinkoff-<service>}
     */
    @Bean
    public MeterBinder tinkoffCircuitBreakerMetrics(CircuitBreakerRegistry circuitBreakerRegistry) {
        return TaggedCircuitBreakerMetrics.ofCircuitBreakerRegistry(circuitBreakerRegistry);
    }

    /**
     * Создаёт привязку метрик rate limiter'ов SDK к Micrometer.
     *
     * @param rateLimiterRegistry реестр, созданный {@link TinkoffResilience4jConfig#rateLimiterRegistry()}
     * @return {@link MeterBinder}, регистрирующий метрики вида
     *         {@code resilience4j.ratelimiter.*} с тегом {@code name=tinkoff-<service>}
     */
    @Bean
    public MeterBinder tinkoffRateLimiterMetrics(RateLimiterRegistry rateLimiterRegistry) {
        return TaggedRateLimiterMetrics.ofRateLimiterRegistry(rateLimiterRegistry);
    }
}
