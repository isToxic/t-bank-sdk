package is.toxic.tbank.sdk.resilience;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RequestNotPermitted;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

/**
 * Перехватчик {@code RestClient}, оборачивающий исходящие REST-запросы SDK в
 * resilience4j-компоненты: rate limiter и circuit breaker.
 *
 * <p>Сервис определяется по пути запроса согласно отображению
 * {@code platforms.t-bank.resilience.path-mapping}; для каждого сервиса
 * используются его собственные экземпляры из {@link TinkoffCircuitBreakers} и
 * {@link TinkoffRateLimiters}. Запросы, путь которых не сопоставлен ни с одним
 * сервисом, выполняются без ограничений.
 *
 * <p>Порядок обёрток: circuit breaker применяется внешним слоем, rate limiter —
 * внутренним, поэтому отклонённый лимитером запрос не влияет на статистику
 * circuit breaker'а.
 *
 * @see TinkoffResilience4jConfig
 * @see TinkoffResilienceProperties
 */
@Slf4j
public class ResilienceClientHttpRequestInterceptor implements ClientHttpRequestInterceptor {

    /** Circuit breaker'ы по именам сервисов. */
    private final TinkoffCircuitBreakers circuitBreakers;

    /** Rate limiter'ы по именам сервисов. */
    private final TinkoffRateLimiters rateLimiters;

    /** Отображение «префикс пути → имя сервиса», отсортированное по убыванию длины префикса. */
    private final List<Map.Entry<String, String>> sortedPathMapping;

    /**
     * Создаёт перехватчик.
     *
     * @param circuitBreakers  контейнер circuit breaker'ов по именам сервисов
     * @param rateLimiters     контейнер rate limiter'ов по именам сервисов
     * @param sortedPathMapping отображение «префикс пути → имя сервиса», отсортированное
     *                          по убыванию длины префикса (см.
     *                          {@link TinkoffResilience4jConfig#sortPathMapping(java.util.Map)})
     * @throws NullPointerException если любой из аргументов равен {@code null}
     */
    public ResilienceClientHttpRequestInterceptor(
            TinkoffCircuitBreakers circuitBreakers,
            TinkoffRateLimiters rateLimiters,
            List<Map.Entry<String, String>> sortedPathMapping) {
        this.circuitBreakers = Objects.requireNonNull(circuitBreakers, "circuitBreakers");
        this.rateLimiters = Objects.requireNonNull(rateLimiters, "rateLimiters");
        this.sortedPathMapping = List.copyOf(Objects.requireNonNull(sortedPathMapping, "sortedPathMapping"));
    }

    /**
     * Выполняет запрос, предварительно применив к нему rate limiter и circuit
     * breaker сервиса, которому принадлежит путь запроса.
     *
     * <p>Если сервис не определён, запрос выполняется без resilience-обёрток.
     * {@link IOException} из транспортного слоя оборачивается Resilience4j в
     * {@link RuntimeException} и распаковывается обратно, чтобы контракт
     * {@code ClientHttpRequestInterceptor} сохранялся.
     *
     * <p>Отклонение запроса лимитером или открытым circuit breaker'ом (деградация
     * сервиса) логируется на уровне {@code warn}, сетевые сбои — на уровне
     * {@code debug}, неожиданные сбои — на уровне {@code error}. В сообщениях
     * фигурируют только имя сервиса, HTTP-метод и путь: заголовки запроса,
     * включая {@code Authorization}, в лог не пишутся.
     *
     * @param request    исходящий HTTP-запрос
     * @param body       тело запроса (может быть пустым массивом)
     * @param execution  терминальное выполнение запроса
     * @return HTTP-ответ, полученный от сервиса
     * @throws IOException если запрос завершился сетевой ошибкой
     * @throws RuntimeException если запрос отклонён resilience-компонентом; причиной служит
     *                          {@link RequestNotPermitted} (превышен лимит запросов сервиса) или
     *                          {@link CallNotPermittedException} (circuit breaker сервиса открыт)
     */
    @Override
    public ClientHttpResponse intercept(
            HttpRequest request,
            byte[] body,
            ClientHttpRequestExecution execution
    ) throws IOException {

        String path = request.getURI().getPath();
        String serviceName = resolveServiceName(path);
        if (serviceName == null) {
            if (log.isDebugEnabled()) {
                log.debug("No service mapped for path '{}': {} request runs without resilience wrappers",
                        path, request.getMethod());
            }
            return execution.execute(request, body);
        }

        CircuitBreaker cb = circuitBreakers.get(serviceName);
        RateLimiter rl = rateLimiters.get(serviceName);

        Supplier<ClientHttpResponse> decorated = () -> {
            try {
                return execution.execute(request, body);
            } catch (IOException e) {
                throw new RuntimeException(e.getMessage(), e);
            }
        };

        if (rl != null) {
            decorated = RateLimiter.decorateSupplier(rl, decorated);
        }

        if (cb != null) {
            decorated = cb.decorateSupplier(decorated);
        }

        if (log.isTraceEnabled()) {
            log.trace("Executing {} {} as service '{}' (rateLimiter={}, circuitBreaker={})",
                    request.getMethod(), path, serviceName, rl != null, cb != null);
        }

        try {
            return decorated.get();
        } catch (RuntimeException e) {
            Throwable cause = e.getCause();
            if (cause instanceof IOException ioException) {
                if (log.isDebugEnabled()) {
                    log.debug("Network error calling service '{}' on {} {}",
                            serviceName, request.getMethod(), path, ioException);
                }
                throw ioException;
            }
            logRejection(e, serviceName, request, path);
            throw new RuntimeException(e.getMessage(), e);
        }
    }

    /**
     * Пишет диагностическое сообщение об отклонении или сбое запроса.
     *
     * <p>Деградация сервиса (исчерпанный лимит, открытый circuit breaker) — это
     * ожидаемое состояние, поэтому фиксируется на уровне {@code warn}. Любой другой
     * {@link RuntimeException} считается неожиданным и логируется с {@code error}
     * и полным stack trace.
     *
     * @param error       исключение, брошенное resilience-обёрткой
     * @param serviceName имя сервиса TINKOFF INVEST API
     * @param request     исходящий HTTP-запрос (заголовки в лог не попадают)
     * @param path        путь запроса
     */
    private void logRejection(RuntimeException error, String serviceName, HttpRequest request, String path) {
        Throwable cause = error.getCause();
        if (error instanceof RequestNotPermitted || cause instanceof RequestNotPermitted) {
            log.warn("Rate limit exhausted for service '{}', rejecting {} {}: {}",
                    serviceName, request.getMethod(), path, messageOf(error));
        } else if (error instanceof CallNotPermittedException || cause instanceof CallNotPermittedException) {
            log.warn("Circuit breaker is open for service '{}', rejecting {} {}: {}",
                    serviceName, request.getMethod(), path, messageOf(error));
        } else {
            log.error("Unexpected error calling service '{}' on {} {}",
                    serviceName, request.getMethod(), path, error);
        }
    }

    /**
     * Возвращает текст исключения, подставляя сообщение причины, если у самого
     * исключения сообщения нет.
     *
     * @param error исключение, из которого извлекается сообщение
     * @return непустое описание ошибки
     */
    private static String messageOf(RuntimeException error) {
        String message = error.getMessage();
        if (message != null && !message.isBlank()) {
            return message;
        }
        Throwable cause = error.getCause();
        return (cause != null) ? cause.toString() : error.getClass().getSimpleName();
    }

    /**
     * Определяет имя сервиса по пути запроса.
     *
     * <p>Сопоставление префиксное: путь совпадает с ключом целиком или начинается с
     * {@code ключ + "/"}. Ключи проверяются в переданном порядке, поэтому список
     * должен быть отсортирован по убыванию длины префикса — иначе более короткий
     * префикс перехватит запросы более длинного.
     *
     * @param path        путь запроса (без схемы, хоста и query)
     * @param pathMapping отображение «префикс пути → имя сервиса»
     * @return имя сервиса или {@code null}, если путь не сопоставлен ни с одним сервисом
     */
    static String resolveServiceName(String path, List<Map.Entry<String, String>> pathMapping) {
        if (path == null || pathMapping == null || pathMapping.isEmpty()) {
            return null;
        }
        for (Map.Entry<String, String> entry : pathMapping) {
            String key = entry.getKey();
            if (key != null && !key.isEmpty() && (path.equals(key) || path.startsWith(key + "/"))) {
                return entry.getValue();
            }
        }
        return null;
    }

    /**
     * Определяет имя сервиса по пути запроса, используя отсортированное отображение
     * из конструктора.
     *
     * @param path путь запроса (без схемы, хоста и query)
     * @return имя сервиса или {@code null}, если путь не сопоставлен ни с одним сервисом
     */
    private String resolveServiceName(String path) {
        return resolveServiceName(path, sortedPathMapping);
    }
}
