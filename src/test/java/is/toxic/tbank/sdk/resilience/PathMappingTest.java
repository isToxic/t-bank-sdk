package is.toxic.tbank.sdk.resilience;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Проверяет сопоставление пути запроса с именем сервиса: известные пути, приоритет
 * более длинного префикса и отсутствие ложных совпадений. Обращение к приватному
 * {@code resolveServiceName} выполняется через рефлексию.
 */
class PathMappingTest {

    @Test
    void mapsKnownPaths() throws Exception {
        Map<String, String> pathMapping = new LinkedHashMap<>();
        pathMapping.put("/instruments", "instruments");
        pathMapping.put("/marketdata", "marketdata");
        pathMapping.put("/operations", "operations");
        pathMapping.put("/orders", "orders");
        pathMapping.put("/sandbox", "sandbox");
        pathMapping.put("/users", "users");
        pathMapping.put("/stoporders", "stoporders");
        pathMapping.put("/signal", "signal");

        var sortedEntries = TinkoffResilience4jConfig.sortPathMapping(pathMapping);
        ResilienceClientHttpRequestInterceptor interceptor = new ResilienceClientHttpRequestInterceptor(
                TinkoffCircuitBreakers.empty(),
                TinkoffRateLimiters.empty(),
                sortedEntries
        );

        Method m = ResilienceClientHttpRequestInterceptor.class.getDeclaredMethod("resolveServiceName", String.class);
        m.setAccessible(true);

        assertThat(m.invoke(interceptor, "/instruments")).isEqualTo("instruments");
        assertThat(m.invoke(interceptor, "/marketdata/candles")).isEqualTo("marketdata");
        assertThat(m.invoke(interceptor, "/orders/postOrder")).isEqualTo("orders");
        assertThat(m.invoke(interceptor, "/users/accounts")).isEqualTo("users");
        assertThat(m.invoke(interceptor, "/operations")).isEqualTo("operations");
        assertThat(m.invoke(interceptor, "/stoporders")).isEqualTo("stoporders");
        assertThat(m.invoke(interceptor, "/sandbox")).isEqualTo("sandbox");
        assertThat(m.invoke(interceptor, "/signal/strategies")).isEqualTo("signal");
        assertThat(m.invoke(interceptor, "/unknown/path")).isNull();
    }

    @Test
    void longerPrefixHasPriority() throws Exception {
        Map<String, String> pathMapping = new LinkedHashMap<>();
        pathMapping.put("/orders", "orders");
        pathMapping.put("/orders/postOrder", "orders-post");
        pathMapping.put("/orders/cancelOrder", "orders-cancel");

        var sortedEntries = TinkoffResilience4jConfig.sortPathMapping(pathMapping);
        ResilienceClientHttpRequestInterceptor interceptor = new ResilienceClientHttpRequestInterceptor(
                TinkoffCircuitBreakers.empty(),
                TinkoffRateLimiters.empty(),
                sortedEntries
        );

        Method m = ResilienceClientHttpRequestInterceptor.class.getDeclaredMethod("resolveServiceName", String.class);
        m.setAccessible(true);

        // Более специфичные (длинные) префиксы должны иметь приоритет
        assertThat(m.invoke(interceptor, "/orders/postOrder")).isEqualTo("orders-post");
        assertThat(m.invoke(interceptor, "/orders/cancelOrder")).isEqualTo("orders-cancel");
        // Общий префикс работает для остальных путей
        assertThat(m.invoke(interceptor, "/orders")).isEqualTo("orders");
        assertThat(m.invoke(interceptor, "/orders/create")).isEqualTo("orders");
    }

    @Test
    void unrelatedPathsDoNotMatch() throws Exception {
        Map<String, String> pathMapping = new LinkedHashMap<>();
        pathMapping.put("/instruments", "instruments");
        pathMapping.put("/orders", "orders");

        var sortedEntries = TinkoffResilience4jConfig.sortPathMapping(pathMapping);
        ResilienceClientHttpRequestInterceptor interceptor = new ResilienceClientHttpRequestInterceptor(
                TinkoffCircuitBreakers.empty(),
                TinkoffRateLimiters.empty(),
                sortedEntries
        );

        Method m = ResilienceClientHttpRequestInterceptor.class.getDeclaredMethod("resolveServiceName", String.class);
        m.setAccessible(true);

        // Несвязанные пути не должны совпадать с префиксом
        assertThat(m.invoke(interceptor, "/instruments-extra")).isNull();
        assertThat(m.invoke(interceptor, "/instruments/extra/path")).isEqualTo("instruments");
        assertThat(m.invoke(interceptor, "/order")).isNull();
        assertThat(m.invoke(interceptor, "/order/foo")).isNull();
    }
}

