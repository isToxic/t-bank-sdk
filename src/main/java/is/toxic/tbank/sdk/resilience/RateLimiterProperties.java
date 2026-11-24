package is.toxic.tbank.sdk.resilience;

import lombok.Getter;
import lombok.Setter;

/**
 * Настройки rate limiter одного сервиса TINKOFF INVEST API.
 *
 * <p>Свойства задаются под префиксом
 * {@code platforms.t-bank.resilience.services.<service>.rate-limiter}.
 *
 * <p>Mutable POJO со значениями по умолчанию: Spring Boot мутирует только те свойства,
 * которые задал пользователь, поэтому каждое значение переопределяется отдельно.
 *
 * <p>Значения проверяются в {@link TinkoffResilienceProperties#validate()} — все они
 * должны быть положительными.
 *
 * @see ServiceResilienceProperties
 */
@Getter
@Setter
public class RateLimiterProperties {

    /**
     * Период обновления лимита (в минутах): лимиты TINKOFF INVEST API заданы
     * в запросах в минуту.
     */
    public static final int DEFAULT_LIMIT_REFRESH_PERIOD_MINUTES = 1;

    /** Время (в секундах), в течение которого поток ждёт разрешения лимитера. */
    public static final int DEFAULT_TIMEOUT_SECONDS = 5;

    /**
     * Число разрешённых запросов за период обновления.
     *
     * <p>Значение по умолчанию отсутствует (равно {@code 0}): лимит задаётся отдельно
     * для каждого сервиса (см. константы {@code *_LIMIT_FOR_PERIOD} в
     * {@link TinkoffResilienceProperties}) и обязан быть положительным.
     */
    private int limitForPeriod;

    /** Период обновления лимита (в минутах); должно быть положительным. */
    private int limitRefreshPeriodMinutes = DEFAULT_LIMIT_REFRESH_PERIOD_MINUTES;

    /** Ожидание разрешения лимитера (в секундах); должно быть положительным. */
    private int timeoutSeconds = DEFAULT_TIMEOUT_SECONDS;

    /**
     * Создаёт независимую копию настроек.
     *
     * <p>Копирование нужно, чтобы дефолтные значения не разделялись между сервисами
     * и перекрытие одного сервиса не затрагивало другие.
     *
     * @return новая копия с теми же значениями
     */
    RateLimiterProperties copy() {
        RateLimiterProperties copy = new RateLimiterProperties();
        copy.limitForPeriod = this.limitForPeriod;
        copy.limitRefreshPeriodMinutes = this.limitRefreshPeriodMinutes;
        copy.timeoutSeconds = this.timeoutSeconds;
        return copy;
    }
}
