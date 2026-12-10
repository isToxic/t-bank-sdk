package is.toxic.tbank.sdk.auth;

import is.toxic.tbank.sdk.config.TinkoffProperties;
import is.toxic.tbank.sdk.rest.TinkoffApiConfig;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.grpc.client.GlobalClientInterceptor;
import org.springframework.web.client.RestClient;

/**
 * Автоконфигурация авторизации SDK: токен по умолчанию и токены, передаваемые в рантайме.
 *
 * <p>Создаёт три бина:
 * <ul>
 *   <li>{@link TinkoffTokenResolver} — правило «токен запроса, иначе {@code platforms.t-bank.token}»;</li>
 *   <li>{@link TinkoffAuthorizationInterceptor} — глобальный gRPC-интерцептор, который
 *       добавляет {@code authorization} ко всем сервисам {@code is.toxic.tbank.sdk.proto};</li>
 *   <li>{@link TinkoffRestApiClientFactory} — клиенты REST под конкретный токен.</li>
 * </ul>
 *
 * <p>Поведение по умолчанию не меняется: без скоупов и явных токенов все запросы идут с
 * {@code platforms.t-bank.token}. Свой {@link TinkoffTokenProvider} в контексте полностью
 * заменяет источник токена (Vault, OAuth2, обновление по сроку действия):
 * <pre>{@code
 * @Bean
 * public TinkoffTokenProvider tinkoffTokenProvider(InvestTokenCache cache) {
 *     return cache::token;
 * }
 * }</pre>
 *
 * <p>gRPC-авторизация отключается свойством {@code platforms.t-bank.grpc.auth-enabled=false}
 * — например, если приложение само ставит {@code CallCredentials} или собственный
 * интерцептор. Свой бин {@link TinkoffAuthorizationInterceptor} или
 * {@code ClientInterceptor} заменяет бины SDK по правилам {@code @ConditionalOnMissingBean}.
 *
 * @see TinkoffTokenResolver
 * @see TinkoffRequestTokens
 * @see TinkoffGrpcTokens
 */
@AutoConfiguration(before = TinkoffApiConfig.class)
@EnableConfigurationProperties(TinkoffProperties.class)
public class TinkoffAuthConfig {

    /** Свойство включения gRPC-авторизации: {@code platforms.t-bank.grpc.auth-enabled}. */
    public static final String GRPC_AUTH_ENABLED_PROPERTY = TinkoffProperties.PREFIX + ".grpc.auth-enabled";

    /**
     * Правило выбора токена: сначала токен текущего запроса, затем {@link TinkoffTokenProvider}
     * из контекста, затем {@code platforms.t-bank.token}.
     *
     * @param properties свойства {@code platforms.t-bank}
     * @param tokenProviders необязательный собственный источник токена
     * @return резолвер токена для REST и gRPC
     */
    @Bean
    @ConditionalOnMissingBean
    public TinkoffTokenResolver tinkoffTokenResolver(
            TinkoffProperties properties, ObjectProvider<TinkoffTokenProvider> tokenProviders) {
        TinkoffTokenProvider defaultProvider = properties::getToken;
        return new TinkoffTokenResolver(tokenProviders.getIfAvailable(() -> defaultProvider));
    }

    /**
     * Глобальный gRPC-интерцептор авторизации. Покрывает все каналы spring-grpc, поэтому
     * правка {@code *GrpcClientsConfig} не требуется.
     *
     * @param tokenResolver правило выбора токена
     * @return интерцептор, добавляющий {@code authorization: Bearer ...}
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = TinkoffProperties.PREFIX, name = "grpc.auth-enabled", matchIfMissing = true)
    @GlobalClientInterceptor
    public TinkoffAuthorizationInterceptor tinkoffAuthorizationInterceptor(TinkoffTokenResolver tokenResolver) {
        return new TinkoffAuthorizationInterceptor(tokenResolver);
    }

    /**
     * Фабрика REST-клиентов под конкретный токен; транспорт общий с бинами SDK.
     *
     * @param tinkoffRestClient транспорт SDK из {@code TinkoffRestClientConfig}
     * @param properties свойства {@code platforms.t-bank}
     * @param tokenResolver правило выбора токена
     * @return фабрика клиентов
     */
    @Bean
    @ConditionalOnMissingBean
    public TinkoffRestApiClientFactory tinkoffRestApiClientFactory(
            @Qualifier("tinkoffRestClient") RestClient tinkoffRestClient,
            TinkoffProperties properties,
            TinkoffTokenResolver tokenResolver) {
        return new TinkoffRestApiClientFactory(tinkoffRestClient, properties.getUrl(), tokenResolver);
    }
}
