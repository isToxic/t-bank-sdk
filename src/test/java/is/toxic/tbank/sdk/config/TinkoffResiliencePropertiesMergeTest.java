package is.toxic.tbank.sdk.config;

import is.toxic.tbank.sdk.resilience.ServiceResilienceProperties;
import is.toxic.tbank.sdk.resilience.TinkoffResilienceProperties;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Проверяет слияние пользовательских значений с дефолтными: частичное
 * переопределение сервиса, отдельного поля или отображения путей не должно
 * сбрасывать остальные значения.
 */
class TinkoffResiliencePropertiesMergeTest {

    @Test
    void partialOverrideKeepsOtherServices() {
        TinkoffResilienceProperties props = new TinkoffResilienceProperties();

        Map<String, ServiceResilienceProperties> override = new LinkedHashMap<>();
        override.put("instruments", ServiceResilienceProperties.withLimitForPeriod(200));
        props.setServices(override);

        assertThat(props.getServices().get("instruments").getRateLimiter().getLimitForPeriod()).isEqualTo(200);
        assertThat(props.getServices()).containsKeys("users", "orders", "marketdata");
        assertThat(props.getServices().get("users").getRateLimiter().getLimitForPeriod())
                .isEqualTo(TinkoffResilienceProperties.USERS_LIMIT_FOR_PERIOD);
        assertThat(props.getPathMapping()).isNotEmpty();
    }

    @Test
    void partialFieldOverrideKeepsNeighbourFields() {
        TinkoffResilienceProperties props = new TinkoffResilienceProperties();
        props.getServices().get("instruments").getRateLimiter().setLimitForPeriod(200);

        assertThat(props.getServices().get("instruments").getRateLimiter().getLimitForPeriod()).isEqualTo(200);
        assertThat(props.getServices().get("instruments").getRateLimiter().getLimitRefreshPeriodMinutes()).isEqualTo(1);
        assertThat(props.getServices().get("instruments").getRateLimiter().getTimeoutSeconds()).isEqualTo(5);
        assertThat(props.getServices().get("instruments").getCircuitBreaker().getMinimumNumberOfCalls()).isEqualTo(10);
    }

    @Test
    void customPathMappingMergesWithDefaults() {
        TinkoffResilienceProperties props = new TinkoffResilienceProperties();

        Map<String, String> override = new LinkedHashMap<>();
        override.put("/custom", "custom-service");
        props.setPathMapping(override);

        assertThat(props.getPathMapping()).containsEntry("/custom", "custom-service");
        assertThat(props.getPathMapping()).containsEntry("/instruments", "instruments");
    }
}
