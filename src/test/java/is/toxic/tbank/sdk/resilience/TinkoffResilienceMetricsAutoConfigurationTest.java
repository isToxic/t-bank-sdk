package is.toxic.tbank.sdk.resilience;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.micrometer.metrics.autoconfigure.MetricsAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Проверяет экспорт метрик resilience в Micrometer: метрики circuit breaker'ов и
 * rate limiter'ов попадают в {@code MeterRegistry} с тегом имени сервиса, контекст
 * стартует и без {@code MeterRegistry}, а при отсутствии {@code TinkoffResilience4jConfig}
 * метрические бины не регистрируются.
 */
class TinkoffResilienceMetricsAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    TinkoffResilience4jConfig.class,
                    TinkoffResilienceMetricsAutoConfiguration.class));

    private final ApplicationContextRunner metricsOnlyRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(TinkoffResilienceMetricsAutoConfiguration.class));

    private final ApplicationContextRunner metricsContextRunner = contextRunner
            .withConfiguration(AutoConfigurations.of(MetricsAutoConfiguration.class));

    @Test
    void bindsResilienceMetricsToMeterRegistry() {
        metricsContextRunner.withUserConfiguration(SimpleMeterRegistryConfiguration.class)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    MeterRegistry registry = context.getBean(MeterRegistry.class);

                    assertThat(registry.find("resilience4j.circuitbreaker.calls")
                            .tag("name", TinkoffResilience4jConfig.registryKey("instruments"))
                            .meter())
                            .isNotNull();
                    assertThat(registry.find("resilience4j.ratelimiter.available.permissions")
                            .tag("name", TinkoffResilience4jConfig.registryKey("instruments"))
                            .meter())
                            .isNotNull();
                });
    }

    @Test
    void contextStartsWithoutMeterRegistry() {
        contextRunner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).doesNotHaveBean(MeterRegistry.class);
            assertThat(context).hasSingleBean(ResilienceClientHttpRequestInterceptor.class);
        });
    }

    @Test
    void skipsMetricsWhenResilience4jConfigIsExcluded() {
        metricsOnlyRunner
                .withConfiguration(AutoConfigurations.of(MetricsAutoConfiguration.class))
                .withUserConfiguration(SimpleMeterRegistryConfiguration.class)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean("tinkoffCircuitBreakerMetrics");
                    assertThat(context).doesNotHaveBean("tinkoffRateLimiterMetrics");
                });
    }

    @Configuration(proxyBeanMethods = false)
    static class SimpleMeterRegistryConfiguration {

        @Bean
        SimpleMeterRegistry simpleMeterRegistry() {
            return new SimpleMeterRegistry();
        }
    }
}
