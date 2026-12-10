package is.toxic.tbank.sdk.auth;

import io.grpc.CallOptions;
import io.grpc.Channel;
import io.grpc.ClientCall;
import io.grpc.ClientInterceptor;
import io.grpc.Metadata;
import io.grpc.MethodDescriptor;
import is.toxic.tbank.sdk.config.TinkoffProperties;
import ru.tinkoff.piapi.contract.v1.GetAccountsRequest;
import ru.tinkoff.piapi.contract.v1.GetAccountsResponse;
import ru.tinkoff.piapi.contract.v1.UsersServiceGrpc;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * gRPC-интерцептор авторизации: какой токен попадает в метаданные {@code authorization}
 * и что происходит, когда заголовок уже проставлен приложением.
 */
class TinkoffAuthorizationInterceptorTest {

    private static final Metadata.Key<String> AUTHORIZATION =
            Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER);

    /** Реальный дескриптор метода: межсериализация не нужна, канал только пишет метаданные. */
    private static final MethodDescriptor<GetAccountsRequest, GetAccountsResponse> ECHO =
            UsersServiceGrpc.getGetAccountsMethod();

    @AfterEach
    void tearDown() {
        TinkoffRequestTokens.clear();
    }

    /** Канал, сохраняющий метаданные вызова, чтобы проверить заголовок авторизации. */
    private static final class RecordingChannel extends Channel {

        private Metadata headers;

        @Override
        public <ReqT, RespT> ClientCall<ReqT, RespT> newCall(
                MethodDescriptor<ReqT, RespT> methodDescriptor, CallOptions callOptions) {
            return new ClientCall<>() {
                @Override
                public void start(Listener<RespT> listener, Metadata headers) {
                    RecordingChannel.this.headers = headers;
                }

                @Override
                public void request(int numMessages) {
                }

                @Override
                public void cancel(String message, Throwable cause) {
                }

                @Override
                public void halfClose() {
                }

                @Override
                public void sendMessage(ReqT message) {
                }
            };
        }

        @Override
        public String authority() {
            return "inprocess";
        }

        private String authorization() {
            return headers == null ? null : headers.get(AUTHORIZATION);
        }
    }

    private static String headerOf(ClientInterceptor interceptor, CallOptions options, Metadata headers) {
        RecordingChannel channel = new RecordingChannel();
        ClientCall<GetAccountsRequest, GetAccountsResponse> call = interceptor.interceptCall(ECHO, options, channel);
        call.start(new ClientCall.Listener<>() {
        }, headers == null ? new Metadata() : headers);
        return channel.authorization();
    }

    @Test
    void addsDefaultTokenWhenThereIsNoRequestToken() {
        ClientInterceptor interceptor =
                new TinkoffAuthorizationInterceptor(new TinkoffTokenResolver(() -> "default-token"));

        assertThat(headerOf(interceptor, CallOptions.DEFAULT, null)).isEqualTo("Bearer default-token");
    }

    @Test
    void addsScopedTokenOfCurrentRequest() {
        ClientInterceptor interceptor =
                new TinkoffAuthorizationInterceptor(new TinkoffTokenResolver(() -> "default-token"));

        try (TinkoffRequestTokens.Scope ignored = TinkoffRequestTokens.use("scoped-token")) {
            assertThat(headerOf(interceptor, CallOptions.DEFAULT, null)).isEqualTo("Bearer scoped-token");
        }
    }

    @Test
    void explicitCallOptionsTokenWinsOverScopeAndDefault() {
        ClientInterceptor interceptor =
                new TinkoffAuthorizationInterceptor(new TinkoffTokenResolver(() -> "default-token"));
        CallOptions options = TinkoffGrpcTokens.withToken(CallOptions.DEFAULT, "explicit-token");

        try (TinkoffRequestTokens.Scope ignored = TinkoffRequestTokens.use("scoped-token")) {
            assertThat(headerOf(interceptor, options, null)).isEqualTo("Bearer explicit-token");
        }
    }

    @Test
    void keepsAuthorizationHeaderSetByApplication() {
        ClientInterceptor interceptor =
                new TinkoffAuthorizationInterceptor(new TinkoffTokenResolver(() -> "default-token"));
        Metadata headers = new Metadata();
        headers.put(AUTHORIZATION, "Bearer app-token");

        assertThat(headerOf(interceptor, CallOptions.DEFAULT, headers)).isEqualTo("Bearer app-token");
    }

    @Test
    void blankDefaultTokenFailsFastWithPropertyAddress() {
        ClientInterceptor interceptor =
                new TinkoffAuthorizationInterceptor(new TinkoffTokenResolver(() -> " "));

        assertThatThrownBy(() -> headerOf(interceptor, CallOptions.DEFAULT, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(TinkoffProperties.TOKEN_PROPERTY + " must be configured (non-blank)");
    }

    @Test
    void nullResolverIsRejected() {
        assertThatThrownBy(() -> new TinkoffAuthorizationInterceptor(null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void toStringDoesNotLeakTokenValue() {
        ClientInterceptor interceptor =
                new TinkoffAuthorizationInterceptor(new TinkoffTokenResolver(() -> "super-secret-token"));

        assertThat(interceptor.toString()).doesNotContain("super-secret-token");
    }
}
