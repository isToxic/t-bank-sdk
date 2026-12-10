package is.toxic.tbank.sdk.auth;

import io.grpc.CallOptions;
import io.grpc.stub.AbstractStub;

/**
 * Токен вызова для gRPC: способ передать Bearer-токен одного запроса, не создавая новый
 * stub и не завися от потока, в котором выполняется вызов.
 *
 * <p>Значение кладётся в {@link CallOptions} под собственным ключом и читается
 * {@link TinkoffAuthorizationInterceptor} при подготовке вызова. Порядок разрешения
 * совпадает с REST: явный токен вызова → скоуп {@link TinkoffRequestTokens} →
 * токен по умолчанию.
 *
 * <p>Примеры:
 * <pre>{@code
 * // на один вызов
 * instrumentsStub.withCallOptions(TinkoffGrpcTokens.withToken(instrumentsStub.getCallOptions(), token))
 *         .getInstrument(request);
 *
 * // на stub целиком (все вызовы из него идут с этим токеном)
 * InstrumentsServiceGrpc.InstrumentsServiceBlockingStub scoped =
 *         TinkoffGrpcTokens.withToken(instrumentsStub, token);
 * }</pre>
 *
 * @see TinkoffAuthorizationInterceptor
 */
public final class TinkoffGrpcTokens {

    /** Ключ {@link CallOptions}, в который кладётся Bearer-токен конкретного вызова. */
    public static final CallOptions.Key<String> TOKEN_KEY = CallOptions.Key.create("tinkoff-bearer-token");

    private TinkoffGrpcTokens() {
    }

    /**
     * Возвращает stub, все вызовы которого идут с указанным токеном. Работает для
     * blocking-, future- и async-stub'ов, включая реактивные.
     *
     * @param stub исходный stub из контекста Spring
     * @param token Bearer-токен вызовов
     * @param <S> тип stub'а
     * @return новый stub с токеном; исходный не меняется
     * @throws IllegalArgumentException если токен пуст
     */
    public static <S extends AbstractStub<S>> S withToken(S stub, String token) {
        if (stub == null) {
            throw new IllegalArgumentException("stub must not be null");
        }
        return stub.withOption(TOKEN_KEY, TinkoffRequestTokens.requireToken(token, "grpc call token"));
    }

    /**
     * Возвращает {@link CallOptions} с указанным токеном для одного вызова.
     *
     * @param options исходные опции вызова, например {@code stub.getCallOptions()}
     * @param token Bearer-токен вызова
     * @return новые опции с токеном
     * @throws IllegalArgumentException если токен пуст
     */
    public static CallOptions withToken(CallOptions options, String token) {
        CallOptions base = (options == null) ? CallOptions.DEFAULT : options;
        return base.withOption(TOKEN_KEY, TinkoffRequestTokens.requireToken(token, "grpc call token"));
    }

    /**
     * Возвращает явный токен вызова, если он задан.
     *
     * @param options опции вызова
     * @return токен из {@link #TOKEN_KEY} или {@code null}
     */
    public static String callToken(CallOptions options) {
        return (options == null) ? null : options.getOption(TOKEN_KEY);
    }
}
