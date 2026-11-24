package is.toxic.tbank.sdk.config;

import is.toxic.tbank.sdk.resilience.ServiceResilienceProperties;
import is.toxic.tbank.sdk.resilience.TinkoffResilienceProperties;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;

/**
 * Проверяет fail-fast-валидацию свойств {@code platforms.t-bank.resilience.*}:
 * значения по умолчанию проходят валидацию, а некорректные значения приводят к
 * {@link IllegalArgumentException} с полным именем проблемного свойства.
 */
class ServiceResiliencePropertiesValidationTest {

    @Test
    void defaultsAreValid() {
        assertThatCode(() -> new TinkoffResilienceProperties().validate())
                .doesNotThrowAnyException();
    }

    @Test
    void rateLimiterLimitForPeriodMustBePositive() {
        TinkoffResilienceProperties props = new TinkoffResilienceProperties();
        props.getServices().get("instruments").getRateLimiter().setLimitForPeriod(0);

        assertThatThrownBy(props::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("platforms.t-bank.resilience.services.instruments.rate-limiter.limit-for-period");
    }

    @Test
    void rateLimiterTimeoutSecondsMustBePositive() {
        TinkoffResilienceProperties props = new TinkoffResilienceProperties();
        props.getServices().get("orders").getRateLimiter().setTimeoutSeconds(0);

        assertThatThrownBy(props::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("platforms.t-bank.resilience.services.orders.rate-limiter.timeout-seconds");
    }

    @Test
    void circuitBreakerThresholdMustBeInRange() {
        TinkoffResilienceProperties props = new TinkoffResilienceProperties();
        props.getServices().get("users").getCircuitBreaker().setFailureRateThreshold(0f);

        assertThatThrownBy(props::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("platforms.t-bank.resilience.services.users.circuit-breaker.failure-rate-threshold");

        props.getServices().get("users").getCircuitBreaker().setFailureRateThreshold(101f);

        assertThatThrownBy(props::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must be in range (0, 100]");
    }

    @Test
    void circuitBreakerParamsMustBePositive() {
        TinkoffResilienceProperties props = new TinkoffResilienceProperties();
        props.getServices().get("marketdata").getCircuitBreaker().setMinimumNumberOfCalls(0);

        assertThatThrownBy(props::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("circuit-breaker.minimum-number-of-calls");

        props = new TinkoffResilienceProperties();
        props.getServices().get("marketdata").getCircuitBreaker().setWaitDurationInSeconds(0);

        assertThatThrownBy(props::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("circuit-breaker.wait-duration-in-seconds");

        props = new TinkoffResilienceProperties();
        props.getServices().get("marketdata").getCircuitBreaker().setSlidingWindowSize(0);

        assertThatThrownBy(props::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("circuit-breaker.sliding-window-size");
    }

    @Test
    void withLimitForPeriodKeepsOtherDefaults() {
        ServiceResilienceProperties properties = ServiceResilienceProperties.withLimitForPeriod(250);

        assertThat(properties.getRateLimiter().getLimitForPeriod()).isEqualTo(250);
        assertThat(properties.getRateLimiter().getLimitRefreshPeriodMinutes())
                .isEqualTo(is.toxic.tbank.sdk.resilience.RateLimiterProperties.DEFAULT_LIMIT_REFRESH_PERIOD_MINUTES);
        assertThat(properties.getCircuitBreaker().getMinimumNumberOfCalls())
                .isEqualTo(is.toxic.tbank.sdk.resilience.CircuitBreakerProperties.DEFAULT_MINIMUM_NUMBER_OF_CALLS);
    }
}
