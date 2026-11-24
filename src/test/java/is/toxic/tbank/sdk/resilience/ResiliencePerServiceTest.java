package is.toxic.tbank.sdk.resilience;

import com.github.tomakehurst.wiremock.WireMockServer;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.ratelimiter.RateLimiterRegistry;
import is.toxic.tbank.sdk.rest.TinkoffApiConfig;
import is.toxic.tbank.sdk.rest.TinkoffRestClientConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Проверяет, что сервисы INVEST API перечислены в контейнерах resilience, для каждого
 * сервиса создаются отдельные circuit breaker и rate limiter и их экземпляры совпадают
 * с экземплярами из реестров Resilience4j по ключу {@code tinkoff-<имя сервиса>}.
 */
class ResiliencePerServiceTest {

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
    void differentServicesHaveDifferentInstances() {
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
            TinkoffRateLimiters limiters = context.getBean(TinkoffRateLimiters.class);
            TinkoffCircuitBreakers circuitBreakers = context.getBean(TinkoffCircuitBreakers.class);

            assertThat(circuitBreakers.services())
                    .containsExactlyInAnyOrder("instruments", "marketdata", "operations", "orders",
                            "stoporders", "users", "sandbox", "signal");
            assertThat(limiters.services())
                    .containsExactlyInAnyOrder("instruments", "marketdata", "operations", "orders",
                            "stoporders", "users", "sandbox", "signal");

            assertThat(limiters.get("instruments")).isNotSameAs(limiters.get("orders"));
            assertThat(circuitBreakers.get("instruments")).isNotSameAs(circuitBreakers.get("orders"));

            // Экземпляры контейнеров совпадают с экземплярами из реестров по ключу реестра
            assertThat(context.getBean(RateLimiterRegistry.class)
                    .rateLimiter(TinkoffResilience4jConfig.registryKey("instruments")))
                    .isSameAs(limiters.get("instruments"));
            assertThat(context.getBean(CircuitBreakerRegistry.class)
                    .circuitBreaker(TinkoffResilience4jConfig.registryKey("orders")))
                    .isSameAs(circuitBreakers.get("orders"));
        });
    }
}
