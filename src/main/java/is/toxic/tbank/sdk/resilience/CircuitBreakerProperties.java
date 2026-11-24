package is.toxic.tbank.sdk.resilience;

import lombok.Getter;
import lombok.Setter;

/**
 * Настройки circuit breaker одного сервиса TINKOFF INVEST API.
 *
 * <p>Свойства задаются под префиксом
 * {@code platforms.t-bank.resilience.services.<service>.circuit-breaker}.
 *
 * <p>Mutable POJO со значениями по умолчанию: Spring Boot мутирует только те свойства,
 * которые задал пользователь, поэтому каждое значение переопределяется отдельно.
 *
 * <p>Значения проверяются в {@link TinkoffResilienceProperties#validate()}: порог
 * неудач должен попадать в диапазон {@code (0, 100]}, остальные значения — быть
 * положительными.
 *
 * @see ServiceResilienceProperties
 */
@Getter
@Setter
public class CircuitBreakerProperties {

    /** Порог доли неудач (в процентах), при котором circuit breaker открывается. */
    public static final float DEFAULT_FAILURE_RATE_THRESHOLD = 50f;

    /** Минимальное число вызовов в окне, прежде чем circuit breaker начнёт замыкаться. */
    public static final int DEFAULT_MINIMUM_NUMBER_OF_CALLS = 10;

    /** Время (в секундах), в течение которого circuit breaker остаётся открытым. */
    public static final int DEFAULT_WAIT_DURATION_IN_SECONDS = 30;

    /** Размер скользящего окна статистики в количестве вызовов. */
    public static final int DEFAULT_SLIDING_WINDOW_SIZE = 20;

    /** Доля неудач в процентах; допустимый диапазон {@code (0, 100]}. */
    private float failureRateThreshold = DEFAULT_FAILURE_RATE_THRESHOLD;

    /** Минимальное число вызовов в окне статистики; должно быть положительным. */
    private int minimumNumberOfCalls = DEFAULT_MINIMUM_NUMBER_OF_CALLS;

    /** Время пребывания в открытом состоянии (в секундах); должно быть положительным. */
    private int waitDurationInSeconds = DEFAULT_WAIT_DURATION_IN_SECONDS;

    /** Размер скользящего окна (в вызовах); должно быть положительным. */
    private int slidingWindowSize = DEFAULT_SLIDING_WINDOW_SIZE;

    /**
     * Создаёт независимую копию настроек.
     *
     * <p>Копирование нужно, чтобы дефолтные значения не разделялись между сервисами
     * и перекрытие одного сервиса не затрагивало другие.
     *
     * @return новая копия с теми же значениями
     */
    CircuitBreakerProperties copy() {
        CircuitBreakerProperties copy = new CircuitBreakerProperties();
        copy.failureRateThreshold = this.failureRateThreshold;
        copy.minimumNumberOfCalls = this.minimumNumberOfCalls;
        copy.waitDurationInSeconds = this.waitDurationInSeconds;
        copy.slidingWindowSize = this.slidingWindowSize;
        return copy;
    }
}
