package is.toxic.tbank.sdk.resilience;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.WireMock;
import io.github.resilience4j.ratelimiter.RateLimiter;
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
 * Проверяет, что rate limiter из {@code TinkoffRateLimiters} — тот же экземпляр, что и
 * в {@code RateLimiterRegistry} по ключу {@code tinkoff-instruments}, и что лимит
 * сервиса {@code instruments} равен лимиту INVEST API (100 разрешённых вызовов).
 */
class RateLimiterAppliedTest {

    private WireMockServer wireMockServer;

    @BeforeEach
    void setup() {
        wireMockServer = new WireMockServer(options().dynamicPort());
        wireMockServer.start();
        WireMock.configureFor("localhost", wireMockServer.port());
    }

    @AfterEach
    void tearDown() {
        if (wireMockServer != null) {
            wireMockServer.stop();
        }
    }

    @Test
    void rateLimiterConfiguredPerService() {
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
            RateLimiter instrumentsRl = limiters.get("instruments");
            assertThat(instrumentsRl).isNotNull();

            RateLimiterRegistry registry = context.getBean(RateLimiterRegistry.class);
            assertThat(registry.rateLimiter(TinkoffResilience4jConfig.registryKey("instruments")))
                    .isSameAs(instrumentsRl);
            var config = instrumentsRl.getRateLimiterConfig();
            assertThat(config.getLimitForPeriod()).isEqualTo(100);
        });
    }
}
