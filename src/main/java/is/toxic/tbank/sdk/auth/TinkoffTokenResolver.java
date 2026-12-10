package is.toxic.tbank.sdk.auth;

import is.toxic.tbank.sdk.config.TinkoffProperties;
import lombok.Getter;

/**
 * Правило выбора Bearer-токена для каждого запроса SDK.
 *
 * <p>Порядок разрешения одинаков для REST и gRPC:
 * <ol>
 *   <li>токен текущего запроса из {@link TinkoffRequestTokens} (скоуп {@code use}/{@code call});</li>
 *   <li>значение {@link TinkoffTokenProvider} — по умолчанию это {@code platforms.t-bank.token}
 *       из {@link TinkoffProperties}, поэтому привычное поведение библиотеки не меняется.</li>
 * </ol>
 *
 * <p>Результат передаётся в {@code HttpBearerAuth} как {@code Supplier}, поэтому берётся
 * заново на каждый запрос: токен можно менять в рантайме без пересоздания клиентов.
 *
 * @see TinkoffAuthConfig
 * @see TinkoffRequestTokens
 */
@Getter
public class TinkoffTokenResolver {

    /** Токен по умолчанию (обычно {@code platforms.t-bank.token} или своя реализация). */
    private final TinkoffTokenProvider defaultTokenProvider;

    /**
     * Создаёт резолвер с указанным токеном по умолчанию.
     *
     * @param defaultTokenProvider источник токена по умолчанию, например {@code properties::getToken}
     */
    public TinkoffTokenResolver(TinkoffTokenProvider defaultTokenProvider) {
        if (defaultTokenProvider == null) {
            throw new IllegalArgumentException("defaultTokenProvider must not be null");
        }
        this.defaultTokenProvider = defaultTokenProvider;
    }

    /**
     * Возвращает токен для текущего запроса.
     *
     * @return токен скоупа, иначе токен по умолчанию
     * @throws IllegalArgumentException если токен по умолчанию не задан — ошибка конфигурации
     *         понятна сразу, вместо запроса без {@code Authorization}
     */
    public String resolveToken() {
        String scoped = TinkoffRequestTokens.currentToken();
        if (scoped != null) {
            return scoped;
        }
        return TinkoffRequestTokens.requireToken(defaultTokenProvider.getToken(), TinkoffProperties.TOKEN_PROPERTY);
    }

    /**
     * Возвращает {@code true}, если для текущего запроса задан отдельный токен.
     *
     * @return наличие токена текущего запроса
     */
    public boolean hasRequestToken() {
        return TinkoffRequestTokens.hasScopedToken();
    }


    /**
     * @return описание без значения токена, чтобы он не попадал в логи
     */
    @Override
    public String toString() {
        return "TinkoffTokenResolver(defaultTokenProvider="
                + defaultTokenProvider.getClass().getName() + ")";
    }
}
