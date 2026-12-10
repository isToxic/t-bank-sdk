package is.toxic.tbank.sdk.auth;

import is.toxic.tbank.sdk.invoker.ApiClient;
import java.util.function.Function;
import org.springframework.web.client.RestClient;

/**
 * Фабрика {@link ApiClient} под конкретный Bearer-токен.
 *
 * <p>Токен в {@link ApiClient} хранится в {@code HttpBearerAuth} как {@code Supplier},
 * поэтому один и тот же транспорт ({@link RestClient} с TLS, пулом и resilience-слоем из
 * {@code TinkoffRestClientConfig}) переиспользуется, а различается только заголовок
 * {@code Authorization}. Это решает две задачи:
 * <ul>
 *   <li>несколько постоянных токенов в одном приложении (мультиарендность, прод и
 *       песочница, несколько счетов) — каждый клиент создаётся один раз и переиспользуется;</li>
 *   <li>токен на каждый запрос там, где {@link TinkoffRequestTokens} не работает: асинхронные,
 *       реактивные и пул-потоки, где значение {@link ThreadLocal} теряется.</li>
 * </ul>
 *
 * <p>Клиент, созданный этим классом, не попадает в контекст Spring и не подменяет бин
 * {@code tinkoffApiClient}: сервисные бины ({@code InstrumentsServiceApi} и остальные)
 * продолжают работать с дефолтным токеном.
 *
 * <p>Пример:
 * <pre>{@code
 * @Autowired
 * private TinkoffRestApiClientFactory clients;
 *
 * InstrumentsServiceApi api = new InstrumentsServiceApi(clients.apiClient(perUserToken));
 * api.instrumentsServiceGetInstruments(request);
 * }</pre>
 *
 * @see TinkoffTokenResolver
 * @see TinkoffRequestTokens
 */
public class TinkoffRestApiClientFactory {

    /** Общий транспорт SDK: TLS, пул соединений и resilience-слой настраиваются один раз. */
    private final RestClient restClient;

    /** Эффективный адрес REST-эндпоинта (прод или песочница) из {@code platforms.t-bank}. */
    private final String basePath;

    /** Резолвер токена для клиентов «как в Spring» — со скоупом и токеном по умолчанию. */
    private final TinkoffTokenResolver tokenResolver;

    /**
     * Создаёт фабрику клиентов.
     *
     * @param restClient транспорт SDK (бин {@code tinkoffRestClient})
     * @param basePath эффективный адрес REST-эндпоинта
     * @param tokenResolver правило выбора токена по умолчанию
     */
    public TinkoffRestApiClientFactory(RestClient restClient, String basePath, TinkoffTokenResolver tokenResolver) {
        if (restClient == null || tokenResolver == null) {
            throw new IllegalArgumentException("restClient and tokenResolver must not be null");
        }
        this.restClient = restClient;
        this.basePath = basePath;
        this.tokenResolver = tokenResolver;
    }

    /**
     * Создаёт клиент с фиксированным токеном. Клиент переиспользуется: создавайте его один
     * раз на токен, а не на запрос.
     *
     * @param token Bearer-токен всех запросов этого клиента
     * @return клиент с указанным токеном
     * @throws IllegalArgumentException если токен пуст
     */
    public ApiClient apiClient(String token) {
        return clientWith(TinkoffRequestTokens.requireToken(token, "api client token"));
    }

    /**
     * Создаёт клиент, который берёт токен из собственного источника на каждый запрос
     * (обновляемый токен, Vault, OAuth2).
     *
     * @param tokenProvider источник токена
     * @return клиент с обновляемым токеном
     */
    public ApiClient apiClient(TinkoffTokenProvider tokenProvider) {
        if (tokenProvider == null) {
            throw new IllegalArgumentException("tokenProvider must not be null");
        }
        return clientWith(() -> TinkoffRequestTokens.requireToken(tokenProvider.getToken(), "api client token"));
    }

    /**
     * Создаёт клиент с тем же правилом выбора токена, что и бины SDK: скоуп текущего
     * запроса, иначе токен по умолчанию.
     *
     * @return клиент, следующий правилу {@link TinkoffTokenResolver}
     */
    public ApiClient defaultApiClient() {
        ApiClient apiClient = new ApiClient(restClient);
        apiClient.setBearerToken(tokenResolver::resolveToken);
        apiClient.setBasePath(basePath);
        return apiClient;
    }

    /**
     * Выполняет действие клиентом с указанным токеном и выбрасывает клиента после действия.
     * Удобно для одиночных запросов под чужим токеном, в том числе в пул-потоках.
     *
     * @param token Bearer-токен запросов внутри действия
     * @param action действие, получающее готовый клиент
     * @param <T> тип результата
     * @return результат действия
     * @throws IllegalArgumentException если токен пуст
     */
    public <T> T withToken(String token, Function<ApiClient, T> action) {
        if (action == null) {
            throw new IllegalArgumentException("action must not be null");
        }
        return action.apply(apiClient(token));
    }

    /**
     * @return эффективный адрес REST-эндпоинта, который получают все клиенты фабрики
     */
    public String getBasePath() {
        return basePath;
    }

    /**
     * @return правило выбора токена по умолчанию
     */
    public TinkoffTokenResolver getTokenResolver() {
        return tokenResolver;
    }

    private ApiClient clientWith(String token) {
        ApiClient apiClient = new ApiClient(restClient);
        apiClient.setBearerToken(token);
        apiClient.setBasePath(basePath);
        return apiClient;
    }

    private ApiClient clientWith(TinkoffTokenProvider provider) {
        ApiClient apiClient = new ApiClient(restClient);
        apiClient.setBearerToken(provider::getToken);
        apiClient.setBasePath(basePath);
        return apiClient;
    }

    /**
     * @return описание без значения токена
     */
    @Override
    public String toString() {
        return "TinkoffRestApiClientFactory(basePath=" + basePath + ")";
    }
}
