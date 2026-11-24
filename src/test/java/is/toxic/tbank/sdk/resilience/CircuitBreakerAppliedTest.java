package is.toxic.tbank.sdk.resilience;

import com.github.tomakehurst.wiremock.WireMockServer;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import is.toxic.tbank.sdk.rest.TinkoffApiConfig;
import is.toxic.tbank.sdk.rest.TinkoffRestClientConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.util.Map;

import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Проверяет, что circuit breaker из {@code TinkoffCircuitBreakers} — тот же экземпляр,
 * что и в {@code CircuitBreakerRegistry} по ключу {@code tinkoff-instruments}, и что
 * он построен со значениями по умолчанию (порог 50%, минимум 10 вызовов, окно 20).
 */
class CircuitBreakerAppliedTest {

    private WireMockServer wireMockServer;

    @BeforeEach
    void setup() {
        wireMockServer = new WireMockServer(options().dynamicPort());
        wireMockServer.start();
    }

    @AfterEach
    void tearDown() {
        if (wireMockServer != null) {
            wireMockServer.stop();
        }
    }

    @Test
    void circuitBreakerConfigured() {
        ApplicationContextRunner contextRunner = new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        TinkoffRestClientConfig.class,
                        TinkoffResilience4jConfig.class,
                        TinkoffApiConfig.class
                ))
                .withPropertyValues(
                        "platforms.t-bank.url=http://localhost:" + wireMockServer.port(),
                        "platforms.t-bank.token=test-token"
                );

        contextRunner.run(context -> {
            TinkoffCircuitBreakers circuitBreakers = context.getBean(TinkoffCircuitBreakers.class);
            CircuitBreaker cb = circuitBreakers.get("instruments");
            assertThat(cb).isNotNull();

            CircuitBreakerRegistry registry = context.getBean(CircuitBreakerRegistry.class);
            // CircuitBreaker из контейнера должен совпадать с CircuitBreaker из registry по ключу
            assertThat(registry.circuitBreaker(TinkoffResilience4jConfig.registryKey("instruments")))
                    .isSameAs(cb);

            var config = cb.getCircuitBreakerConfig();
            assertThat(config.getFailureRateThreshold()).isEqualTo(50f);
            assertThat(config.getMinimumNumberOfCalls()).isEqualTo(10);
            assertThat(config.getSlidingWindowSize()).isEqualTo(20);
        });
    }
}
