package is.toxic.tbank.sdk.resilience;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.ratelimiter.RequestNotPermitted;
import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpResponse;

/**
 * Проверяет поведение {@code ResilienceClientHttpRequestInterceptor} без Spring-контекста:
 * пути вне отображения идут мимо resilience-слоя, открытый circuit breaker и исчерпанный
 * rate limiter блокируют вызов, а ошибки нижележащего исполнения не подменяются
 * resilience-исключениями.
 */
class ResilienceInterceptorBehaviorTest {

    private static final List<Map.Entry<String, String>> MAPPING = List.of(
            Map.entry("/tinkoff/invest/instruments", "instruments"));

    @org.junit.jupiter.api.Test
    void unmappedPathBypassesResilience() throws IOException {
        CircuitBreaker cb = circuitBreaker();
        cb.transitionToOpenState();
        RateLimiter rl = exhaustedRateLimiter();
        ResilienceClientHttpRequestInterceptor interceptor =
                interceptor(cb, rl, MAPPING);

        RecordingExecution execution = new RecordingExecution();
        try (ClientHttpResponse response = interceptor.intercept(
                request("/tinkoff/invest/marketData/candles"), new byte[0], execution)) {

            assertThat(execution.calls).isEqualTo(1);
            assertThat(response.getStatusCode().value()).isEqualTo(200);
        }
        assertThat(cb.getMetrics().getNumberOfFailedCalls()).isZero();
    }

    @org.junit.jupiter.api.Test
    void openCircuitBreakerShortCircuitsMappedCall() {
        CircuitBreaker cb = circuitBreaker();
        cb.transitionToOpenState();
        ResilienceClientHttpRequestInterceptor interceptor =
                interceptor(cb, rateLimiter(), MAPPING);

        RecordingExecution execution = new RecordingExecution();
        assertThatThrownBy(() -> interceptor.intercept(
                request("/tinkoff/invest/instruments"), new byte[0], execution))
                .isInstanceOf(RuntimeException.class)
                .cause().isInstanceOf(CallNotPermittedException.class);

        assertThat(execution.calls).isZero();
    }

    @org.junit.jupiter.api.Test
    void exhaustedRateLimiterRejectsSecondCall() throws IOException {
        RateLimiter rl = exhaustedRateLimiter();
        ResilienceClientHttpRequestInterceptor interceptor =
                interceptor(circuitBreaker(), rl, MAPPING);

        RecordingExecution execution = new RecordingExecution();
        try (ClientHttpResponse ignored = interceptor.intercept(
                request("/tinkoff/invest/instruments"), new byte[0], execution)) {
            // first permit is consumed by the call above
        }

        assertThatThrownBy(() -> interceptor.intercept(
                request("/tinkoff/invest/instruments"), new byte[0], execution))
                .isInstanceOf(RuntimeException.class)
                .cause().isInstanceOf(RequestNotPermitted.class);

        assertThat(execution.calls).isEqualTo(1);
    }

    @org.junit.jupiter.api.Test
    void ioExceptionPropagatesUnchangedAndIsRecordedByBreaker() {
        CircuitBreaker cb = circuitBreaker();
        ResilienceClientHttpRequestInterceptor interceptor =
                interceptor(cb, rateLimiter(), MAPPING);

        IOException boom = new IOException("network down");
        ClientHttpRequestExecution failing = (req, body) -> {
            throw boom;
        };

        Throwable thrown = catchThrowable(() -> interceptor.intercept(
                request("/tinkoff/invest/instruments"), new byte[0], failing));

        assertThat(thrown).isSameAs(boom);
        assertThat(cb.getMetrics().getNumberOfFailedCalls()).isEqualTo(1);
    }

    @org.junit.jupiter.api.Test
    void emptyComponentsPassRequestsThrough() throws IOException {
        ResilienceClientHttpRequestInterceptor interceptor =
                new ResilienceClientHttpRequestInterceptor(
                        TinkoffCircuitBreakers.empty(), TinkoffRateLimiters.empty(), MAPPING);

        RecordingExecution execution = new RecordingExecution();
        try (ClientHttpResponse ignored = interceptor.intercept(
                request("/tinkoff/invest/instruments"), new byte[0], execution)) {
            assertThat(execution.calls).isEqualTo(1);
        }
    }

    private static ResilienceClientHttpRequestInterceptor interceptor(
            CircuitBreaker cb, RateLimiter rl, List<Map.Entry<String, String>> mapping) {
        return new ResilienceClientHttpRequestInterceptor(
                new TinkoffCircuitBreakers(Map.of("instruments", cb)),
                new TinkoffRateLimiters(Map.of("instruments", rl)),
                mapping);
    }

    private static CircuitBreaker circuitBreaker() {
        return CircuitBreaker.of("test", CircuitBreakerConfig.custom()
                .failureRateThreshold(1)
                .minimumNumberOfCalls(1)
                .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.COUNT_BASED)
                .slidingWindowSize(1)
                .waitDurationInOpenState(Duration.ofSeconds(10))
                .build());
    }

    private static RateLimiter rateLimiter() {
        return RateLimiter.of("test", RateLimiterConfig.custom()
                .limitForPeriod(100)
                .limitRefreshPeriod(Duration.ofMinutes(1))
                .timeoutDuration(Duration.ZERO)
                .build());
    }

    private static RateLimiter exhaustedRateLimiter() {
        return RateLimiter.of("test", RateLimiterConfig.custom()
                .limitForPeriod(1)
                .limitRefreshPeriod(Duration.ofHours(1))
                .timeoutDuration(Duration.ZERO)
                .build());
    }

    private static HttpRequest request(String path) {
        return new HttpRequest() {
            @Override
            public HttpMethod getMethod() {
                return HttpMethod.POST;
            }

            @Override
            public URI getURI() {
                return URI.create("https://example.test" + path);
            }

            @Override
            public HttpHeaders getHeaders() {
                return new HttpHeaders();
            }

            @Override
            public Map<String, Object> getAttributes() {
                return Map.of();
            }
        };
    }

    private static final class RecordingExecution implements ClientHttpRequestExecution {

        private int calls;

        @Override
        public ClientHttpResponse execute(HttpRequest request, byte[] body) {
            calls++;
            return new StubResponse();
        }
    }

    private static final class StubResponse implements ClientHttpResponse {

        @Override
        public HttpStatus getStatusCode() {
            return HttpStatus.OK;
        }

        @Override
        public String getStatusText() {
            return "OK";
        }

        @Override
        public HttpHeaders getHeaders() {
            return new HttpHeaders();
        }

        @Override
        public InputStream getBody() {
            return new ByteArrayInputStream("{\"trackingId\":\"t\"}".getBytes());
        }

        @Override
        public void close() {
            // nothing to release
        }
    }
}
