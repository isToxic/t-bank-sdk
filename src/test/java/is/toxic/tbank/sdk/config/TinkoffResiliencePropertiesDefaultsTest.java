package is.toxic.tbank.sdk.config;

import is.toxic.tbank.sdk.resilience.CircuitBreakerProperties;
import is.toxic.tbank.sdk.resilience.RateLimiterProperties;
import is.toxic.tbank.sdk.resilience.ServiceResilienceProperties;
import is.toxic.tbank.sdk.resilience.TinkoffResilienceProperties;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Проверяет значения по умолчанию {@code TinkoffResilienceProperties}: набор
 * сервисов INVEST API, лимиты rate limiter'а, параметры circuit breaker'а и
 * независимость значений между экземплярами свойств.
 */
class TinkoffResiliencePropertiesDefaultsTest {

    @Test
    void loadsDefaultsOnConstructor() {
        TinkoffResilienceProperties props = new TinkoffResilienceProperties();
        assertThat(props.getServices()).isNotEmpty();
        assertThat(props.getServices()).containsKeys("instruments", "users", "operations", "marketdata", "stoporders", "sandbox", "orders", "signal");
        assertThat(props.getPathMapping()).isEqualTo(TinkoffResilienceProperties.DEFAULT_PATH_MAPPING);
    }

    @Test
    void defaultInstrumentsValues() {
        ServiceResilienceProperties p = new TinkoffResilienceProperties().getServices().get("instruments");
        RateLimiterProperties rl = p.getRateLimiter();
        CircuitBreakerProperties cb = p.getCircuitBreaker();
        assertThat(rl.getLimitForPeriod()).isEqualTo(100);
        assertThat(rl.getLimitRefreshPeriodMinutes()).isEqualTo(1);
        assertThat(rl.getTimeoutSeconds()).isEqualTo(5);
        assertThat(cb.getFailureRateThreshold()).isEqualTo(50f);
        assertThat(cb.getMinimumNumberOfCalls()).isEqualTo(10);
        assertThat(cb.getWaitDurationInSeconds()).isEqualTo(30);
        assertThat(cb.getSlidingWindowSize()).isEqualTo(20);
    }

    @Test
    void defaultsAreNotSharedBetweenInstances() {
        TinkoffResilienceProperties first = new TinkoffResilienceProperties();
        first.getServices().get("instruments").getRateLimiter().setLimitForPeriod(999);
        assertThat(new TinkoffResilienceProperties().getServices().get("instruments").getRateLimiter().getLimitForPeriod())
                .isEqualTo(TinkoffResilienceProperties.INSTRUMENTS_LIMIT_FOR_PERIOD);
    }
}
