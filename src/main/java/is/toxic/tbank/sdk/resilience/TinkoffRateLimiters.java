package is.toxic.tbank.sdk.resilience;

import io.github.resilience4j.ratelimiter.RateLimiter;
import java.util.Map;
import java.util.Set;

/**
 * Типизированный контейнер rate limiter'ов SDK по одному на сервис.
 *
 * <p>Заменяет {@code Map<String, RateLimiter>} в публичном API: исключает
 * коллизию с другими {@code Map}-бинами приложения и делает инъекцию
 * однозначной. Ключи — имена сервисов ({@code instruments}, {@code orders}, ...),
 * а не ключи реестра (см. {@link TinkoffResilience4jConfig#registryKey(String)}).
 */
public final class TinkoffRateLimiters {

    /** Rate limiter'ы по именам сервисов (копия исходного отображения). */
    private final Map<String, RateLimiter> byService;

    /**
     * Создаёт контейнер по отображению «имя сервиса → rate limiter».
     *
     * @param byService отображение; копируется, поэтому последующие изменения
     *                  исходного отображения на контейнер не влияют
     */
    TinkoffRateLimiters(Map<String, RateLimiter> byService) {
        this.byService = Map.copyOf(byService);
    }

    /**
     * Создаёт пустой контейнер (резерв для тестов и опциональной инъекции).
     *
     * @return контейнер без rate limiter'ов
     */
    public static TinkoffRateLimiters empty() {
        return new TinkoffRateLimiters(Map.of());
    }

    /**
     * Возвращает rate limiter сервиса.
     *
     * @param service имя сервиса ({@code instruments}, {@code orders}, ...)
     * @return rate limiter сервиса или {@code null}, если сервис не настроен
     */
    public RateLimiter get(String service) {
        return byService.get(service);
    }

    /**
     * Возвращает имена сервисов, для которых созданы rate limiter'ы.
     *
     * @return неизменяемое множество имён сервисов
     */
    public Set<String> services() {
        return byService.keySet();
    }
}
