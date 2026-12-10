package is.toxic.tbank.sdk.auth;

import is.toxic.tbank.sdk.config.TinkoffProperties;
import is.toxic.tbank.sdk.rest.TinkoffApiConfig;
import is.toxic.tbank.sdk.rest.TinkoffRestClientConfig;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.grpc.client.GlobalClientInterceptor;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Проверяет автоконфигурацию {@link TinkoffAuthConfig}: состав бинов, приоритет
 * пользовательских бинов {@link TinkoffTokenProvider} и {@link TinkoffTokenResolver},
 * отключение gRPC-авторизации свойством {@code platforms.t-bank.grpc.auth-enabled=false}
 * и пометку интерцептора как глобального.
 */
class TinkoffAuthAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    TinkoffRestClientConfig.class,
                    TinkoffAuthConfig.class,
                    TinkoffApiConfig.class))
            .withPropertyValues(
                    "platforms.t-bank.url=http://localhost:9",
                    "platforms.t-bank.token=default-token");

    @Test
    void registersTokenBeansAndGlobalGrpcInterceptor() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(TinkoffTokenResolver.class);
            assertThat(context).hasSingleBean(TinkoffAuthorizationInterceptor.class);
            assertThat(context).hasSingleBean(TinkoffRestApiClientFactory.class);
            assertThat(context.getBean(TinkoffTokenResolver.class).resolveToken()).isEqualTo("default-token");
            assertThat(context.getBean(TinkoffRestApiClientFactory.class).getBasePath())
                    .isEqualTo("http://localhost:9");
        });
    }

    @Test
    void defaultTokenApiRemainsAvailable() {
        contextRunner.run(context -> {
            TinkoffTokenResolver resolver = context.getBean(TinkoffTokenResolver.class);

            assertThat(resolver.hasRequestToken()).isFalse();
            assertThat(resolver.resolveToken()).isEqualTo("default-token");
            assertThat(context.getBean(TinkoffApiConfig.class)).isNotNull();
        });
    }

    @Test
    void requestTokenWinsOverDefaultInsideContext() {
        contextRunner.run(context -> {
            TinkoffTokenResolver resolver = context.getBean(TinkoffTokenResolver.class);

            String token = TinkoffRequestTokens.call("runtime-token", resolver::resolveToken);

            assertThat(token).isEqualTo("runtime-token");
            assertThat(resolver.resolveToken()).isEqualTo("default-token");
        });
    }

    @Test
    void userProvidedTokenProviderReplacesConfiguredToken() {
        contextRunner
                .withBean(TinkoffTokenProvider.class, () -> () -> "provider-token")
                .run(context -> assertThat(context.getBean(TinkoffTokenResolver.class).resolveToken())
                        .isEqualTo("provider-token"));
    }

    @Test
    void userProvidedResolverIsReused() {
        TinkoffTokenResolver custom = new TinkoffTokenResolver(() -> "custom-resolver");

        contextRunner
                .withBean(TinkoffTokenResolver.class, () -> custom)
                .run(context -> {
                    assertThat(context).hasSingleBean(TinkoffTokenResolver.class);
                    assertThat(context.getBean(TinkoffTokenResolver.class)).isSameAs(custom);
                    assertThat(context).hasSingleBean(TinkoffAuthorizationInterceptor.class);
                });
    }

    @Test
    void grpcAuthorizationCanBeDisabled() {
        contextRunner
                .withPropertyValues("platforms.t-bank.grpc.auth-enabled=false")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(TinkoffAuthorizationInterceptor.class);
                    assertThat(context).hasSingleBean(TinkoffTokenResolver.class);
                    assertThat(context.getBean(TinkoffProperties.class).getGrpc().isAuthEnabled()).isFalse();
                });
    }

    @Test
    void grpcAuthorizationIsEnabledByDefault() {
        contextRunner.run(context ->
                assertThat(context.getBean(TinkoffProperties.class).getGrpc().isAuthEnabled()).isTrue());
    }

    @Test
    void grpcInterceptorBeanIsMarkedGlobal() throws NoSuchMethodException {
        Method factory = TinkoffAuthConfig.class.getMethod("tinkoffAuthorizationInterceptor",
                TinkoffTokenResolver.class);

        assertThat(factory.isAnnotationPresent(GlobalClientInterceptor.class)).isTrue();
    }
}
