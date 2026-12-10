package is.toxic.tbank.sdk.auth;

import io.grpc.CallOptions;
import io.grpc.Channel;
import io.grpc.ClientCall;
import io.grpc.ClientInterceptors;
import io.grpc.Metadata;
import io.grpc.MethodDescriptor;
import io.grpc.Status;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.tinkoff.piapi.contract.v1.GetAccountsRequest;
import ru.tinkoff.piapi.contract.v1.GetAccountsResponse;
import ru.tinkoff.piapi.contract.v1.UsersServiceGrpc;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Проверяет авторизацию реальных gRPC-stub'ов: сгенерированный stub вызывается через
 * цепочку «interceptor + захватывающий канал», поэтому видно, какой {@code authorization}
 * ушёл в метаданные конкретного вызова. Приоритет: явный токен вызова, затем токен
 * текущего запроса, затем дефолтный токен конфигурации.
 */
class TinkoffGrpcPerRequestTokenTest {

    private static final Metadata.Key<String> AUTHORIZATION =
            Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER);

    private final AtomicReference<String> seenAuthorization = new AtomicReference<>();
    private final AtomicReference<Object> seenRequest = new AtomicReference<>();

    private UsersServiceGrpc.UsersServiceBlockingStub stub;

    @BeforeEach
    void buildInterceptedChannel() {
        TinkoffTokenResolver resolver = new TinkoffTokenResolver(() -> "default-token");
        Channel channel = ClientInterceptors.intercept(
                new CapturingChannel(), new TinkoffAuthorizationInterceptor(resolver));
        stub = UsersServiceGrpc.newBlockingStub(channel);
    }

    @AfterEach
    void tearDown() {
        TinkoffRequestTokens.clear();
    }

    @Test
    void plainStubSendsConfiguredDefaultToken() {
        stub.getAccounts(GetAccountsRequest.getDefaultInstance());

        assertThat(seenAuthorization.get()).isEqualTo("Bearer default-token");
        assertThat(seenRequest.get()).isInstanceOf(GetAccountsRequest.class);
    }

    @Test
    void stubBuiltWithTokenSendsThatToken() {
        UsersServiceGrpc.UsersServiceBlockingStub tokenStub =
                TinkoffGrpcTokens.withToken(stub, "stub-token");

        tokenStub.getAccounts(GetAccountsRequest.getDefaultInstance());

        assertThat(seenAuthorization.get()).isEqualTo("Bearer stub-token");
    }

    @Test
    void ordinaryStubFollowsTokenOfCurrentRequest() {
        TinkoffRequestTokens.run("scoped-token", () -> stub.getAccounts(GetAccountsRequest.getDefaultInstance()));
        assertThat(seenAuthorization.get()).isEqualTo("Bearer scoped-token");

        stub.getAccounts(GetAccountsRequest.getDefaultInstance());
        assertThat(seenAuthorization.get()).isEqualTo("Bearer default-token");
    }

    @Test
    void tokenOfCallOverridesTokenOfCurrentRequest() {
        UsersServiceGrpc.UsersServiceBlockingStub tokenStub = TinkoffGrpcTokens.withToken(stub, "explicit-token");

        TinkoffRequestTokens.run("scoped-token", () -> tokenStub.getAccounts(GetAccountsRequest.getDefaultInstance()));

        assertThat(seenAuthorization.get()).isEqualTo("Bearer explicit-token");
    }

    @Test
    void sameStubServesDifferentAccountsSequentially() {
        TinkoffRequestTokens.run("first-token", () -> stub.getAccounts(GetAccountsRequest.getDefaultInstance()));
        assertThat(seenAuthorization.get()).isEqualTo("Bearer first-token");

        TinkoffRequestTokens.run("second-token", () -> stub.getAccounts(GetAccountsRequest.getDefaultInstance()));
        assertThat(seenAuthorization.get()).isEqualTo("Bearer second-token");
    }

    /** Канал, который записывает метаданные вызова и сразу отвечает пустым ответом. */
    private final class CapturingChannel extends Channel {

        @Override
        public String authority() {
            return "t-bank-sdk-test";
        }

        @Override
        public <ReqT, RespT> ClientCall<ReqT, RespT> newCall(
                MethodDescriptor<ReqT, RespT> methodDescriptor, CallOptions callOptions) {
            return new CapturingClientCall<>(methodDescriptor);
        }
    }

    private final class CapturingClientCall<ReqT, RespT> extends ClientCall<ReqT, RespT> {

        private final MethodDescriptor<ReqT, RespT> method;
        private Listener<RespT> responseListener;

        private CapturingClientCall(MethodDescriptor<ReqT, RespT> method) {
            this.method = method;
        }

        @Override
        public void start(Listener<RespT> listener, Metadata headers) {
            this.responseListener = listener;
            seenAuthorization.set(headers.get(AUTHORIZATION));
        }

        @Override
        @SuppressWarnings("unchecked")
        public void sendMessage(ReqT message) {
            seenRequest.set(message);
            responseListener.onMessage((RespT) answerFor(method));
            responseListener.onClose(Status.OK, new Metadata());
        }

        @Override
        public void request(int numMessages) {
        }

        @Override
        public void halfClose() {
        }

        @Override
        public void cancel(String message, Throwable cause) {
        }

        private Object answerFor(MethodDescriptor<ReqT, RespT> descriptor) {
            if (UsersServiceGrpc.getGetAccountsMethod().equals(descriptor)) {
                return GetAccountsResponse.getDefaultInstance();
            }
            throw new IllegalArgumentException("Unexpected method: " + descriptor.getFullMethodName());
        }
    }
}
