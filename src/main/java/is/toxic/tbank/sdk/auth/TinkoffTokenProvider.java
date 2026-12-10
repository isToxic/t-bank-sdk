package is.toxic.tbank.sdk.auth;

/**
 * Источник Bearer-токена INVEST API.
 *
 * <p>Интерфейс разделяет «токен по умолчанию из конфигурации» и «токен, который приложение
 * получает в рантайме» (Vault, OAuth2, обновление по сроку действия, отдельный токен на
 * пользователя или на контур). Реализация подключается к REST и gRPC-клиентам SDK через
 * {@link TinkoffTokenResolver} и подменяет токен по умолчанию без изменения остальной
 * конфигурации.
 *
 * <p>Пример (токен из внешнего хранилища):
 * <pre>{@code
 * @Bean
 * public TinkoffTokenProvider tinkoffTokenProvider(VaultSecrets vault) {
 *     return vault::currentInvestToken;   // вызывается на каждый запрос
 * }
 * }</pre>
 *
 * <p>Метод вызывается на каждый исходящий запрос, поэтому реализация должна быть дешёвой
 * (кэш, переиспользование) и потокобезопасной.
 *
 * @see TinkoffTokenResolver
 * @see TinkoffRequestTokens
 */
@FunctionalInterface
public interface TinkoffTokenProvider {

    /**
     * Возвращает Bearer-токен, который нужно подставить в текущий запрос.
     *
     * @return Bearer-токен; {@code null} или пустое значение приводят к понятной ошибке
     *         конфигурации вместо запроса без авторизации
     */
    String getToken();
}
