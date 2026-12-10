package is.toxic.tbank.sdk.auth;

import com.github.tomakehurst.wiremock.WireMockServer;
import is.toxic.tbank.sdk.bot.api.UsersServiceApi;
import is.toxic.tbank.sdk.invoker.ApiClient;
import is.toxic.tbank.sdk.model.V1GetAccountsRequest;
import is.toxic.tbank.sdk.rest.TinkoffApiConfig;
import is.toxic.tbank.sdk.rest.TinkoffRestClientConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Проверяет REST-транспорт живыми запросами к WireMock: один и тот же биновский
 * {@code UsersServiceApi} отправляет дефолтный токен, а в скоупе
 * {@link TinkoffRequestTokens} — токен конкретного запроса; клиент из
 * {@link TinkoffRestApiClientFactory} всегда несёт только свой токен.
 *
 * <p>Resilience-автоконфигурация намеренно не подключена: тест проверяет заголовок
 * {@code Authorization}, а не лимиты.
 */
class TinkoffRestPerRequestTokenTest {

    private static final String GET_ACCOUNTS_PATH =
            "/tinkoff.public.invest.api.contract.v1.UsersService/GetAccounts";

    private WireMockServer wireMockServer;
    private ApplicationContextRunner contextRunner;

    @BeforeEach
    void startWireMock() {
        wireMockServer = new WireMockServer(options().dynamicPort());
        wireMockServer.start();
        wireMockServer.stubFor(post(urlPathEqualTo(GET_ACCOUNTS_PATH))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"accounts\":[]}")));

        contextRunner = new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        TinkoffRestClientConfig.class,
                        TinkoffAuthConfig.class,
                        TinkoffApiConfig.class))
                .withPropertyValues(
                        "platforms.t-bank.url=http://localhost:" + wireMockServer.port(),
                        "platforms.t-bank.token=default-token");
    }

    @AfterEach
    void stopWireMock() {
        wireMockServer.stop();
        TinkoffRequestTokens.clear();
    }

    @Test
    void defaultBinUsesConfiguredTokenAndScopeOverridesItPerRequest() {
        contextRunner.run(context -> {
            UsersServiceApi api = context.getBean(UsersServiceApi.class);

            api.usersServiceGetAccounts(new V1GetAccountsRequest());
            verifyHeaderCarries("Bearer default-token");

            TinkoffRequestTokens.run("scoped-token",
                    () -> api.usersServiceGetAccounts(new V1GetAccountsRequest()));
            verifyHeaderCarries("Bearer scoped-token");

            api.usersServiceGetAccounts(new V1GetAccountsRequest());
            verifyHeaderCarries("Bearer default-token");
        });
    }

    @Test
    void perTokenApiClientCarriesOnlyItsOwnToken() {
        contextRunner.run(context -> {
            TinkoffRestApiClientFactory factory = context.getBean(TinkoffRestApiClientFactory.class);
            ApiClient tokenClient = factory.apiClient("per-client-token");

            new UsersServiceApi(tokenClient).usersServiceGetAccounts(new V1GetAccountsRequest());
            verifyHeaderCarries("Bearer per-client-token");

            TinkoffRequestTokens.run("scoped-token", () ->
                    new UsersServiceApi(tokenClient).usersServiceGetAccounts(new V1GetAccountsRequest()));
            verifyHeaderCarries("Bearer per-client-token");
        });
    }

    @Test
    void withTokenRunsActionAgainstClientOfThatToken() {
        contextRunner.run(context -> {
            TinkoffRestApiClientFactory factory = context.getBean(TinkoffRestApiClientFactory.class);

            var response = factory.withToken("lambda-token", client ->
                    new UsersServiceApi(client).usersServiceGetAccounts(new V1GetAccountsRequest())
                            .getAccounts());

            assertThat(response).isNotNull();
            verifyHeaderCarries("Bearer lambda-token");
        });
    }

    @Test
    void tokenProviderClientReReadsTokenOnEveryRequest() {
        contextRunner.run(context -> {
            java.util.concurrent.atomic.AtomicInteger calls = new java.util.concurrent.atomic.AtomicInteger();
            ApiClient rotating = context.getBean(TinkoffRestApiClientFactory.class)
                    .apiClient(() -> "rotating-token-" + calls.incrementAndGet());
            UsersServiceApi api = new UsersServiceApi(rotating);

            api.usersServiceGetAccounts(new V1GetAccountsRequest());
            api.usersServiceGetAccounts(new V1GetAccountsRequest());

            verifyHeaderCarries("Bearer rotating-token-1");
            verifyHeaderCarries("Bearer rotating-token-2");
        });
    }

    private void verifyHeaderCarries(String authorization) {
        wireMockServer.verify(postRequestedFor(urlPathEqualTo(GET_ACCOUNTS_PATH))
                .withHeader("Authorization", equalTo(authorization)));
    }
}
