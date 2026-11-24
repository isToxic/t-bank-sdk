package is.toxic.tbank.sdk.resilience;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.util.Map;
import java.util.Set;

/**
 * Типизированный контейнер circuit breaker'ов SDK по одному на сервис.
 *
 * <p>Заменяет {@code Map<String, CircuitBreaker>} в публичном API: исключает
 * коллизию с другими {@code Map}-бинами приложения и делает инъекцию
 * однозначной. Ключи — имена сервисов ({@code instruments}, {@code orders}, ...),
 * а не ключи реестра (см. {@link TinkoffResilience4jConfig#registryKey(String)}).
 */
public final class TinkoffCircuitBreakers {

    /** Circuit breaker'ы по именам сервисов (копия исходного отображения). */
    private final Map<String, CircuitBreaker> byService;

    /**
     * Создаёт контейнер по отображению «имя сервиса → circuit breaker».
     *
     * @param byService отображение; копируется, поэтому последующие изменения
     *                  исходного отображения на контейнер не влияют
     */
    TinkoffCircuitBreakers(Map<String, CircuitBreaker> byService) {
        this.byService = Map.copyOf(byService);
    }

    /**
     * Создаёт пустой контейнер (резерв для тестов и опциональной инъекции).
     *
     * @return контейнер без circuit breaker'ов
     */
    public static TinkoffCircuitBreakers empty() {
        return new TinkoffCircuitBreakers(Map.of());
    }

    /**
     * Возвращает circuit breaker сервиса.
     *
     * @param service имя сервиса ({@code instruments}, {@code orders}, ...)
     * @return circuit breaker сервиса или {@code null}, если сервис не настроен
     */
    public CircuitBreaker get(String service) {
        return byService.get(service);
    }

    /**
     * Возвращает имена сервисов, для которых созданы circuit breaker'ы.
     *
     * @return неизменяемое множество имён сервисов
     */
    public Set<String> services() {
        return byService.keySet();
    }
}
