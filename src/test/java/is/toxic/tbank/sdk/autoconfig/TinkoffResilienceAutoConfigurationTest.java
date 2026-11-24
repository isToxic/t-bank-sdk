package is.toxic.tbank.sdk.autoconfig;

import is.toxic.tbank.sdk.resilience.ResilienceClientHttpRequestInterceptor;
import is.toxic.tbank.sdk.resilience.TinkoffCircuitBreakers;
import is.toxic.tbank.sdk.resilience.TinkoffRateLimiters;
import is.toxic.tbank.sdk.resilience.TinkoffResilience4jConfig;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Проверяет, что {@code TinkoffResilience4jConfig} регистрирует контейнеры
 * circuit breaker'ов ({@code TinkoffCircuitBreakers}) и rate limiter'ов
 * ({@code TinkoffRateLimiters}), а также {@code ResilienceClientHttpRequestInterceptor},
 * и что компоненты доступны по именам сервисов INVEST API.
 */
class TinkoffResilienceAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(TinkoffResilience4jConfig.class));

    @Test
    void createsResilienceBeans() {
        contextRunner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(TinkoffCircuitBreakers.class);
            assertThat(context).hasSingleBean(TinkoffRateLimiters.class);
            assertThat(context).getBean(ResilienceClientHttpRequestInterceptor.class).isNotNull();

            TinkoffCircuitBreakers circuitBreakers = context.getBean(TinkoffCircuitBreakers.class);
            TinkoffRateLimiters limiters = context.getBean(TinkoffRateLimiters.class);
            assertThat(circuitBreakers.get("instruments")).isNotNull();
            assertThat(circuitBreakers.get("orders")).isNotNull();
            assertThat(limiters.get("instruments")).isNotNull();
            assertThat(limiters.get("orders")).isNotNull();
        });
    }
}
