package is.toxic.tbank.sdk.auth;

import is.toxic.tbank.sdk.invoker.ApiClient;
import is.toxic.tbank.sdk.invoker.auth.HttpBearerAuth;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Юнит-тесты фабрики REST-клиентов: эффективный Bearer-токен каждого клиента
 * читается из {@link HttpBearerAuth} без HTTP-запросов.
 */
class TinkoffRestApiClientFactoryTest {

    private static final String BASE_PATH = "https://invest-public-api.tinkoff.ru/rest";

    private final RestClient restClient = RestClient.create();

    @AfterEach
    void clearScopes() {
        TinkoffRequestTokens.clear();
    }

    private static String bearerOf(ApiClient apiClient) {
        return ((HttpBearerAuth) apiClient.getAuthentication("Bearer")).getBearerToken();
    }

    @Test
    void apiClientWithFixedTokenUsesItAndSharedBasePath() {
        TinkoffRestApiClientFactory factory =
                new TinkoffRestApiClientFactory(restClient, BASE_PATH, new TinkoffTokenResolver(() -> "default-token"));
        ApiClient apiClient = factory.apiClient("fixed-token");
        assertThat(bearerOf(apiClient)).isEqualTo("fixed-token");
        assertThat(apiClient.getBasePath()).isEqualTo(BASE_PATH);
    }

    @Test
    void apiClientWithProviderReadsTokenOnEveryAccess() {
        TinkoffRestApiClientFactory factory =
                new TinkoffRestApiClientFactory(restClient, BASE_PATH, new TinkoffTokenResolver(() -> "default-token"));
        StringBuilder current = new StringBuilder("first");
        ApiClient apiClient = factory.apiClient(current::toString);
        assertThat(bearerOf(apiClient)).isEqualTo("first");
        current.setLength(0);
        current.append("second");
        assertThat(bearerOf(apiClient)).isEqualTo("second");
    }

    @Test
    void defaultApiClientFollowsScopeThenDefault() {
        TinkoffRestApiClientFactory factory =
                new TinkoffRestApiClientFactory(restClient, BASE_PATH, new TinkoffTokenResolver(() -> "default-token"));
        ApiClient apiClient = factory.defaultApiClient();
        assertThat(bearerOf(apiClient)).isEqualTo("default-token");
        try (TinkoffRequestTokens.Scope ignored = TinkoffRequestTokens.use("scoped-token")) {
            assertThat(bearerOf(apiClient)).isEqualTo("scoped-token");
        }
        assertThat(bearerOf(apiClient)).isEqualTo("default-token");
    }

    @Test
    void withTokenRunsActionWithDedicatedClient() {
        TinkoffRestApiClientFactory factory =
                new TinkoffRestApiClientFactory(restClient, BASE_PATH, new TinkoffTokenResolver(() -> "default-token"));
        String token = factory.withToken("one-shot", client -> bearerOf(client));
        assertThat(token).isEqualTo("one-shot");
    }

    @Test
    void blankOrMissingTokensAreRejected() {
        TinkoffRestApiClientFactory factory =
                new TinkoffRestApiClientFactory(restClient, BASE_PATH, new TinkoffTokenResolver(() -> "default-token"));
        assertThatThrownBy(() -> factory.apiClient(" "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("api client token");
        assertThatThrownBy(() -> factory.apiClient((String) null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("api client token");
        assertThatThrownBy(() -> factory.apiClient((TinkoffTokenProvider) null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("tokenProvider must not be null");
    }

    @Test
    void constructorGuardsAndAccessors() {
        TinkoffTokenResolver resolver = new TinkoffTokenResolver(() -> "default-token");
        assertThatThrownBy(() -> new TinkoffRestApiClientFactory(null, BASE_PATH, resolver))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("restClient and tokenResolver must not be null");
        assertThatThrownBy(() -> new TinkoffRestApiClientFactory(restClient, BASE_PATH, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("restClient and tokenResolver must not be null");

        TinkoffRestApiClientFactory factory = new TinkoffRestApiClientFactory(restClient, BASE_PATH, resolver);
        assertThat(factory.getBasePath()).isEqualTo(BASE_PATH);
        assertThat(factory.getTokenResolver()).isSameAs(resolver);
        assertThat(factory).hasToString("TinkoffRestApiClientFactory(basePath=" + BASE_PATH + ")");
    }
}
