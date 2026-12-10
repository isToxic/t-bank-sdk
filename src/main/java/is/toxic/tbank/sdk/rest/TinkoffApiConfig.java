package is.toxic.tbank.sdk.rest;


import is.toxic.tbank.sdk.auth.TinkoffTokenResolver;
import is.toxic.tbank.sdk.bot.api.*;
import is.toxic.tbank.sdk.config.TinkoffProperties;
import is.toxic.tbank.sdk.invoker.ApiClient;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.web.client.RestClient;

/**
 * Автоконфигурация REST-клиентов TINKOFF INVEST API.
 *
 * <p>Создаёт общий {@link ApiClient} (transport — {@link RestClient} из
 * {@link TinkoffRestClientConfig}) и по одному бину на каждый сервис API:
 * {@link InstrumentsServiceApi}, {@link MarketDataServiceApi},
 * {@link StopOrdersServiceApi}, {@link OperationsServiceApi},
 * {@link SignalServiceApi}, {@link OrdersServiceApi}, {@link SandboxServiceApi},
 * {@link UsersServiceApi}. Все бины используют один и тот же {@link ApiClient},
 * поэтому настройки адреса и токена применяются ко всем сервисам сразу.
 *
 * <p>Адрес и Bearer-токен берутся из {@link TinkoffProperties}: эффективный адрес
 * определяется свойством {@code platforms.t-bank.url}, а при его отсутствии —
 * режимом {@code platforms.t-bank.mode} (по умолчанию {@code prod}).
 *
 * <p>Конфигурация регистрируется через
 * {@code META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports}
 * и отключается свойством {@code spring.autoconfigure.exclude}.
 *
 * @see TinkoffRestClientConfig
 * @see TinkoffProperties
 */
@AutoConfiguration
@EnableConfigurationProperties(TinkoffProperties.class)
@RequiredArgsConstructor
public class TinkoffApiConfig {

    /** Свойства {@code platforms.t-bank}: токен и эффективный адрес REST-эндпоинта. */
    private final TinkoffProperties tinkoffProperties;

    /** REST-клиент SDK из {@link TinkoffRestClientConfig} (с TLS, пулом и resilience-слоем). */
    private final RestClient tinkoffRestClient;

    /**
     * Создаёт общий OpenAPI-клиент SDK.
     *
     * <p>Клиент настраивается Bearer-токеном через {@link TinkoffTokenResolver} — значение
     * берётся заново на каждый запрос (токен текущего запроса, иначе
     * {@code platforms.t-bank.token}) — и базовым адресом из {@link TinkoffProperties#getUrl()}
     * — значением в том виде, в котором оно задано (с нормализацией обрамляющих пробелов
     * и завершающих слэшей).
     *
     * @param tokenResolverProvider правило выбора токена из {@code TinkoffAuthConfig}; если автоконфигурация
     *        авторизации отключена, используется токен из {@code platforms.t-bank.token}
     * @return настроенный {@link ApiClient} с именем бина {@code tinkoffApiClient}
     */
    @Bean
    public ApiClient tinkoffApiClient(ObjectProvider<TinkoffTokenResolver> tokenResolverProvider) {
        TinkoffTokenResolver tokenResolver = tokenResolverProvider
                .getIfAvailable(() -> new TinkoffTokenResolver(tinkoffProperties::getToken));
        ApiClient apiClient = new ApiClient(tinkoffRestClient);
        apiClient.setBearerToken(tokenResolver::resolveToken);
        apiClient.setBasePath(tinkoffProperties.getUrl());
        return apiClient;
    }

    /**
     * Создаёт REST-клиент сервиса инструментов (инструменты, расписания, дивиденды).
     *
     * @param apiClient общий клиент SDK, настроенный {@link #tinkoffApiClient()}
     * @return бин {@link InstrumentsServiceApi}
     */
    @Bean
    public InstrumentsServiceApi instrumentsServiceApi(@Qualifier("tinkoffApiClient") ApiClient apiClient) {
        return new InstrumentsServiceApi(apiClient);
    }

    /**
     * Создаёт REST-клиент сервиса рыночных данных (котировки, свечи, стаканы).
     *
     * @param apiClient общий клиент SDK, настроенный {@link #tinkoffApiClient()}
     * @return бин {@link MarketDataServiceApi}
     */
    @Bean
    public MarketDataServiceApi marketDataServiceApi(@Qualifier("tinkoffApiClient") ApiClient apiClient) {
        return new MarketDataServiceApi(apiClient);
    }

    /**
     * Создаёт REST-клиент сервиса стоп-заявок.
     *
     * @param apiClient общий клиент SDK, настроенный {@link #tinkoffApiClient()}
     * @return бин {@link StopOrdersServiceApi}
     */
    @Bean
    public StopOrdersServiceApi stopOrdersServiceApi(@Qualifier("tinkoffApiClient") ApiClient apiClient) {
        return new StopOrdersServiceApi(apiClient);
    }

    /**
     * Создаёт REST-клиент сервиса операций и портфеля.
     *
     * @param apiClient общий клиент SDK, настроенный {@link #tinkoffApiClient()}
     * @return бин {@link OperationsServiceApi}
     */
    @Bean
    public OperationsServiceApi operationsServiceApi(@Qualifier("tinkoffApiClient") ApiClient apiClient) {
        return new OperationsServiceApi(apiClient);
    }

    /**
     * Создаёт REST-клиент сервиса инвестиционных идей (signals).
     *
     * @param apiClient общий клиент SDK, настроенный {@link #tinkoffApiClient()}
     * @return бин {@link SignalServiceApi}
     */
    @Bean
    public SignalServiceApi signalServiceApi(@Qualifier("tinkoffApiClient") ApiClient apiClient) {
        return new SignalServiceApi(apiClient);
    }

    /**
     * Создаёт REST-клиент сервиса заявок.
     *
     * @param apiClient общий клиент SDK, настроенный {@link #tinkoffApiClient()}
     * @return бин {@link OrdersServiceApi}
     */
    @Bean
    public OrdersServiceApi ordersServiceApi(@Qualifier("tinkoffApiClient") ApiClient apiClient) {
        return new OrdersServiceApi(apiClient);
    }

    /**
     * Создаёт REST-клиент сервиса песочницы (sandbox-контур).
     *
     * <p>Наличие отдельного клиента не меняет адрес: sandbox-адрес задаётся режимом
     * {@code platforms.t-bank.mode=sandbox} или свойством {@code platforms.t-bank.url}.
     *
     * @param apiClient общий клиент SDK, настроенный {@link #tinkoffApiClient()}
     * @return бин {@link SandboxServiceApi}
     */
    @Bean
    public SandboxServiceApi sandboxServiceApi(@Qualifier("tinkoffApiClient") ApiClient apiClient) {
        return new SandboxServiceApi(apiClient);
    }

    /**
     * Создаёт REST-клиент сервиса пользователей (счета, статус).
     *
     * @param apiClient общий клиент SDK, настроенный {@link #tinkoffApiClient()}
     * @return бин {@link UsersServiceApi}
     */
    @Bean
    public UsersServiceApi usersServiceApi(@Qualifier("tinkoffApiClient") ApiClient apiClient) {
        return new UsersServiceApi(apiClient);
    }


}
