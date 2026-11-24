package is.toxic.tbank.sdk.rest;

import lombok.extern.slf4j.Slf4j;
import org.apache.hc.client5.http.classic.HttpClient;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.config.TlsConfig;
import org.apache.hc.client5.http.impl.DefaultClientConnectionReuseStrategy;
import org.apache.hc.client5.http.impl.DefaultHttpRequestRetryStrategy;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.http.ssl.TLS;
import org.apache.hc.core5.pool.PoolReusePolicy;
import org.apache.hc.core5.util.TimeValue;
import org.apache.hc.core5.util.Timeout;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import is.toxic.tbank.sdk.resilience.ResilienceClientHttpRequestInterceptor;

/**
 * HTTP-транспорт SDK: пул соединений Apache HttpClient 5, {@link RestClient} и
 * необязательное подключение resilience-интерцептора.
 *
 * <p>Конфигурация собирается слоями: {@link TlsConfig} и {@link ConnectionConfig} →
 * {@link PoolingHttpClientConnectionManager} → {@link HttpClient} →
 * {@link HttpComponentsClientHttpRequestFactory} → {@link RestClient}.
 *
 * <p>Каждый бин помечен {@link ConditionalOnMissingBean}: приложение может переопределить
 * любой слой (TLS, connection manager, {@link HttpClient}, request factory или сам
 * {@link RestClient}), не отключая автоконфигурацию целиком.
 *
 * <p>{@link #tinkoffRestClient} получает {@link ResilienceClientHttpRequestInterceptor}
 * через {@link ObjectProvider}: если автоконфигурация {@code TinkoffResilience4jConfig}
 * исключена через {@code spring.autoconfigure.exclude}, клиент строится без
 * circuit breaker и rate limiter.
 *
 * <p>Значения по умолчанию: 50 соединений на маршрут и 400 всего, вытеснение
 * простаивающих соединений через 30 с, до 3 повторных попыток с интервалом 100 мс
 * (транспортный retry, независимый от resilience-слоя), TLS 1.2 и 1.3.
 *
 * @see TinkoffApiConfig
 * @see ResilienceClientHttpRequestInterceptor
 */
@Slf4j
@AutoConfiguration(before = TinkoffApiConfig.class)
public class TinkoffRestClientConfig {

    /** Сколько секунд поток ждёт освобождения соединения из пула. */
    private static final int CONNECTION_REQUEST_TIMEOUT_SECONDS = 60;

    /** Таймаут handshake TLS в секундах. */
    private static final int TLS_HANDSHAKE_TIMEOUT_SECONDS = 30;

    /** Интервал в секундах, по истечении которого неактивные соединения закрываются. */
    private static final int EVICT_IDLE_CONNECTIONS_SECONDS = 30;

    /** Максимум одновременных соединений к одному хосту. */
    private static final int MAX_CONNECTIONS_PER_ROUTE = 50;

    /** Максимум соединений во всём пуле. */
    private static final int MAX_CONNECTIONS_TOTAL = 400;

    /** Число повторных попыток при сетевой ошибке транспорта. */
    private static final int MAX_RETRIES = 3;

    /** Пауза между повторными попытками в миллисекундах. */
    private static final int RETRY_INTERVAL_MILLIS = 100;

    /**
     * Создаёт {@link RestClient} — HTTP-клиент, на котором работают все REST-клиенты SDK.
     *
     * <p>Интерцептор resilience подключается только при его наличии в контексте.
     *
     * @param clientHttpRequestFactory factory на базе {@link HttpClient} из {@link #tinkoffHttpClient(RequestConfig, PoolingHttpClientConnectionManager)}
     * @param resilienceInterceptor    необязательный {@link ResilienceClientHttpRequestInterceptor}
     * @return настроенный {@link RestClient} с именем бина {@code tinkoffRestClient}
     */
    @Bean
    @ConditionalOnMissingBean
    public RestClient tinkoffRestClient(
            @Qualifier("tinkoffClientHttpRequestFactory") HttpComponentsClientHttpRequestFactory clientHttpRequestFactory,
            ObjectProvider<ResilienceClientHttpRequestInterceptor> resilienceInterceptor) {
        RestClient.Builder builder = RestClient.builder()
                .requestFactory(clientHttpRequestFactory);
        ResilienceClientHttpRequestInterceptor interceptor = resilienceInterceptor.getIfAvailable();
        if (interceptor != null) {
            builder.requestInterceptor(interceptor);
            log.info("TINKOFF INVEST API REST client is protected by rate limiting and circuit breaking");
        } else {
            log.warn("Resilience interceptor is not available: TINKOFF INVEST API REST client runs "
                    + "without rate limiting and circuit breaking");
        }
        return builder.build();
    }

    /**
     * Создаёт factory, связывающий {@link RestClient} с Apache HttpClient 5.
     *
     * @param httpClient клиент из {@link #tinkoffHttpClient(RequestConfig, PoolingHttpClientConnectionManager)}
     * @return {@link HttpComponentsClientHttpRequestFactory} с именем бина {@code tinkoffClientHttpRequestFactory}
     */
    @Bean
    @ConditionalOnMissingBean
    public HttpComponentsClientHttpRequestFactory tinkoffClientHttpRequestFactory(@Qualifier("tinkoffHttpClient") HttpClient httpClient) {
        return new HttpComponentsClientHttpRequestFactory(httpClient);
    }

    /**
     * Создаёт {@link HttpClient} с пулом соединений, повторными попытками и вытеснением
     * простаивающих соединений.
     *
     * <p>Повторные попытки на этом уровне покрывают только транспортные сбои и безопасные
     * методы; бизнес-retry и защита от перегрузки выполняются resilience-слоем.
     *
     * @param requestConfig             параметры запросов из {@link #tinkoffRequestConfig()}
     * @param httpClientConnectionManager пул соединений из {@link #tinkoffPoolingHttpClientConnectionManager(ConnectionConfig, TlsConfig)}
     * @return {@link HttpClient} с именем бина {@code tinkoffHttpClient}
     */
    @Bean
    @ConditionalOnMissingBean
    public HttpClient tinkoffHttpClient(@Qualifier("tinkoffRequestConfig") RequestConfig requestConfig,
                                         @Qualifier("tinkoffPoolingHttpClientConnectionManager") PoolingHttpClientConnectionManager httpClientConnectionManager) {
        return HttpClients.custom()
                .setDefaultRequestConfig(requestConfig)
                .setConnectionManager(httpClientConnectionManager)
                .setConnectionReuseStrategy(DefaultClientConnectionReuseStrategy.INSTANCE)
                .evictIdleConnections(TimeValue.ofSeconds(EVICT_IDLE_CONNECTIONS_SECONDS))
                .setRetryStrategy(new DefaultHttpRequestRetryStrategy(
                        MAX_RETRIES,
                        TimeValue.ofMilliseconds(RETRY_INTERVAL_MILLIS)))
                .build();
    }

    /**
     * Создаёт параметры запросов: таймаут ожидания соединения из пула — 60 с.
     *
     * @return {@link RequestConfig} с именем бина {@code tinkoffRequestConfig}
     */
    @Bean
    @ConditionalOnMissingBean
    public RequestConfig tinkoffRequestConfig() {
        return RequestConfig.custom()
                .setConnectionRequestTimeout(Timeout.ofSeconds(CONNECTION_REQUEST_TIMEOUT_SECONDS))
                .build();
    }

    /**
     * Создаёт пул соединений: до 50 соединений на маршрут и до 400 суммарно, политика переиспользования FIFO.
     *
     * @param connectionConfig параметры соединения из {@link #tinkoffConnectionConfig()}
     * @param tlsConfig        параметры TLS из {@link #tinkoffTlsConfig()}
     * @return {@link PoolingHttpClientConnectionManager} с именем бина {@code tinkoffPoolingHttpClientConnectionManager}
     */
    @Bean
    @ConditionalOnMissingBean
    public PoolingHttpClientConnectionManager tinkoffPoolingHttpClientConnectionManager(
            @Qualifier("tinkoffConnectionConfig") ConnectionConfig connectionConfig,
            @Qualifier("tinkoffTlsConfig") TlsConfig tlsConfig) {
        if (log.isDebugEnabled()) {
            log.debug("Building TINKOFF INVEST API connection pool: maxConnPerRoute={}, maxConnTotal={}, "
                            + "evictIdleConnections={}s, connectionRequestTimeout={}s, tlsHandshakeTimeout={}s",
                    MAX_CONNECTIONS_PER_ROUTE, MAX_CONNECTIONS_TOTAL,
                    EVICT_IDLE_CONNECTIONS_SECONDS, CONNECTION_REQUEST_TIMEOUT_SECONDS,
                    TLS_HANDSHAKE_TIMEOUT_SECONDS);
        }
        return PoolingHttpClientConnectionManagerBuilder.create()
                .setDefaultConnectionConfig(connectionConfig)
                .setMaxConnPerRoute(MAX_CONNECTIONS_PER_ROUTE)
                .setMaxConnTotal(MAX_CONNECTIONS_TOTAL)
                .setDefaultTlsConfig(tlsConfig)
                .setConnPoolPolicy(PoolReusePolicy.FIFO)
                .build();
    }

    /**
     * Создаёт параметры соединения со значениями по умолчанию Apache HttpClient 5.
     *
     * <p>Бин вынесен отдельно, чтобы приложение могло переопределить таймауты чтения и
     * времени жизни соединения без замены всего пула.
     *
     * @return {@link ConnectionConfig} с именем бина {@code tinkoffConnectionConfig}
     */
    @Bean
    @ConditionalOnMissingBean
    public ConnectionConfig tinkoffConnectionConfig() {
        return ConnectionConfig.custom()
                .build();
    }

    /**
     * Создаёт параметры TLS: таймаут рукопожатия 30 с, протоколы TLS 1.2 и 1.3.
     *
     * @return {@link TlsConfig} с именем бина {@code tinkoffTlsConfig}
     */
    @Bean
    @ConditionalOnMissingBean
    public TlsConfig tinkoffTlsConfig() {
        return TlsConfig.custom()
                .setHandshakeTimeout(Timeout.ofSeconds(TLS_HANDSHAKE_TIMEOUT_SECONDS))
                .setSupportedProtocols(TLS.V_1_2, TLS.V_1_3)
                .build();
    }

}
