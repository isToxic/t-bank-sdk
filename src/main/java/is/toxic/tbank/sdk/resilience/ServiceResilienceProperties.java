package is.toxic.tbank.sdk.resilience;

import lombok.Getter;

/**
 * Набор настроек resilience (rate limiter + circuit breaker) для одного сервиса TINKOFF INVEST API.
 *
 * <p>Элемент карты {@code platforms.t-bank.resilience.services.<service>}. Spring Boot
 * биндит вложенные свойства (например,
 * {@code services.instruments.rate-limiter.limit-for-period}) прямо во вложенные
 * {@link RateLimiterProperties} и {@link CircuitBreakerProperties}, не затрагивая
 * соседние свойства.
 *
 * @see TinkoffResilienceProperties
 */
@Getter
public class ServiceResilienceProperties {

    /** Настройки ограничения частоты запросов сервиса. */
    private RateLimiterProperties rateLimiter = new RateLimiterProperties();

    /** Настройки защитного выключателя сервиса. */
    private CircuitBreakerProperties circuitBreaker = new CircuitBreakerProperties();

    /**
     * Создаёт настройки сервиса с указанным лимитом запросов; остальные значения
     * остаются дефолтными.
     *
     * @param limitForPeriod число разрешённых запросов за период обновления
     * @return настройки сервиса с заданным лимитом
     */
    public static ServiceResilienceProperties withLimitForPeriod(int limitForPeriod) {
        ServiceResilienceProperties properties = new ServiceResilienceProperties();
        properties.rateLimiter.setLimitForPeriod(limitForPeriod);
        return properties;
    }

    /**
     * Создаёт независимую копию настроек сервиса вместе с вложенными настройками.
     *
     * <p>Копирование нужно, чтобы дефолтные значения не разделялись между сервисами
     * и перекрытие одного сервиса не затрагивало другие.
     *
     * @return новая копия с теми же значениями
     */
    ServiceResilienceProperties copy() {
        ServiceResilienceProperties copy = new ServiceResilienceProperties();
        copy.rateLimiter = this.rateLimiter.copy();
        copy.circuitBreaker = this.circuitBreaker.copy();
        return copy;
    }
}
