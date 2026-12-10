package is.toxic.tbank.sdk.auth;

import io.grpc.CallOptions;
import io.grpc.Channel;
import io.grpc.ClientCall;
import io.grpc.ClientInterceptor;
import io.grpc.ForwardingClientCall.SimpleForwardingClientCall;
import io.grpc.Metadata;
import io.grpc.MethodDescriptor;
import is.toxic.tbank.sdk.config.TinkoffProperties;

/**
 * Подставляет {@code Authorization: Bearer <token>} в каждый gRPC-запрос INVEST API.
 *
 * <p>gRPC-заглушки из {@code is.toxic.tbank.sdk.proto} создаёт spring-grpc, поэтому
 * авторизация добавляется глобальным интерцептором, а не правкой сгенерированного кода:
 * один бин покрывает все сервисы (Instruments, MarketData, Operations, Orders, StopOrders,
 * Sandbox, Users и stream-сервисы).
 *
 * <p>Токен выбирается {@link TinkoffTokenResolver} в момент подготовки вызова, в потоке
 * вызывающего кода, поэтому порядок одинаков для всех видов stub'ов: явный токен вызова
 * ({@link TinkoffGrpcTokens#withToken(io.grpc.CallOptions, String)}) → скоуп
 * {@link TinkoffRequestTokens} → токен по умолчанию.
 *
 * <p>Если заголовок {@code authorization} уже установлен (свой интерцептор приложения,
 * {@code CallCredentials}), значение не перезаписывается.
 *
 * @see TinkoffAuthConfig
 * @see TinkoffGrpcTokens
 */
public class TinkoffAuthorizationInterceptor implements ClientInterceptor {

    /** Метатаданная INVEST API: Bearer-токен передаётся в метаданных {@code authorization}. */
    static final Metadata.Key<String> AUTHORIZATION =
            Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER);

    /** Префикс схемы Bearer, который ожидает INVEST API. */
    static final String BEARER_PREFIX = "Bearer ";

    private final TinkoffTokenResolver tokenResolver;

    /**
     * Создаёт интерцептор с указанным правилом выбора токена.
     *
     * @param tokenResolver резолвер токена текущего запроса
     */
    public TinkoffAuthorizationInterceptor(TinkoffTokenResolver tokenResolver) {
        if (tokenResolver == null) {
            throw new IllegalArgumentException("tokenResolver must not be null");
        }
        this.tokenResolver = tokenResolver;
    }

    /**
     * Добавляет заголовок авторизации к вызову.
     *
     * @param method дескриптор метода
     * @param callOptions опции вызова, возможно с явным токеном
     * @param next канал, которому передаётся вызов
     * @param <ReqT> тип запроса
     * @param <RespT> тип ответа
     * @return вызов с подставленным заголовком
     * @throws IllegalArgumentException если токен не задан ни одним способом
     */
    @Override
    public <ReqT, RespT> ClientCall<ReqT, RespT> interceptCall(
            MethodDescriptor<ReqT, RespT> method, CallOptions callOptions, Channel next) {
        String explicit = TinkoffGrpcTokens.callToken(callOptions);
        String token = (explicit != null) ? explicit : tokenResolver.resolveToken();
        String headerValue = BEARER_PREFIX
                + TinkoffRequestTokens.requireToken(token, TinkoffProperties.TOKEN_PROPERTY);
        return new SimpleForwardingClientCall<>(next.newCall(method, callOptions)) {
            @Override
            public void start(Listener<RespT> responseListener, Metadata headers) {
                if (headers.get(AUTHORIZATION) == null) {
                    headers.put(AUTHORIZATION, headerValue);
                }
                super.start(responseListener, headers);
            }
        };
    }

    /**
     * @return описание без значения токена
     */
    @Override
    public String toString() {
        return "TinkoffAuthorizationInterceptor(" + tokenResolver + ")";
    }
}
