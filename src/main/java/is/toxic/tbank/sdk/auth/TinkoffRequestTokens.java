package is.toxic.tbank.sdk.auth;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Supplier;

/**
 * Токен текущего запроса: позволяет задать Bearer-токен «на вызов», не создавая новый
 * клиент и не меняя конфигурацию приложения.
 *
 * <p>Токен хранится в {@link ThreadLocal} в виде стека, поэтому скоупы можно вкладывать
 * (запрос с токеном A внутри запроса с токеном B), а вложенный скоуп всегда возвращается
 * к внешнему токену после завершения. REST и gRPC-клиенты SDK читают значение из этого
 * скоупа до значения из {@link TinkoffTokenProvider}, поэтому порядок разрешения одинаков
 * для обоих транспортов: явный токен вызова → скоуп → токен по умолчанию.
 *
 * <p>Скоуп действует только в потоке, в котором открыт, и обязан быть закрыт. Способы:
 * <ul>
 *   <li>{@link #call(String, Supplier)} или {@link #run(String, Runnable)} — скоуп закрывается
 *       автоматически, это предпочтительный вариант;</li>
 *   <li>{@link #use(String)} в {@code try}-with-resources;</li>
 *   <li>{@link #clear()} в {@code finally} — только если скоуп открыт вне блока
 *       (например, в сервлет-фильтре).</li>
 * </ul>
 *
 * <p>Асинхронные и реактивные цепочки переходят на другие потоки Spring, поэтому для них
 * скоуп не работает: используйте отдельный {@link is.toxic.tbank.sdk.invoker.ApiClient} из
 * {@link TinkoffRestApiClientFactory#apiClient(String)} либо явную передачу токена в gRPC
 * через {@link TinkoffGrpcTokens#withToken(io.grpc.CallOptions, String)}.
 *
 * @see TinkoffTokenResolver
 * @see TinkoffRestApiClientFactory
 */
public final class TinkoffRequestTokens {

    /** Стек токенов текущего потока; {@code null} означает «скоуп не открывался». */
    private static final ThreadLocal<Deque<String>> SCOPED_TOKENS = new ThreadLocal<>();

    private TinkoffRequestTokens() {
    }

    /**
     * Открывает скоуп с указанным токеном. Обязан быть закрыт (try-with-resources),
     * иначе токен останется видимым для последующих запросов этого потока.
     *
     * @param token Bearer-токен для запросов внутри скоупа
     * @return закрываемый скоуп
     * @throws IllegalArgumentException если токен пуст
     */
    public static Scope use(String token) {
        Deque<String> stack = SCOPED_TOKENS.get();
        if (stack == null) {
            stack = new ArrayDeque<>(4);
            SCOPED_TOKENS.set(stack);
        }
        stack.push(requireToken(token, "scoped token"));
        return new Scope(stack);
    }

    /**
     * Выполняет действие с токеном текущего запроса и восстанавливает предыдущий токен.
     *
     * @param token Bearer-токен для запросов внутри действия
     * @param action действие, из которого возвращаются все сделанные запросы
     * @param <T> тип результата
     * @return результат действия
     * @throws IllegalArgumentException если токен пуст
     */
    public static <T> T call(String token, Supplier<T> action) {
        try (Scope scope = use(token)) {
            return action.get();
        }
    }

    /**
     * Выполняет действие без результата с токеном текущего запроса.
     *
     * @param token Bearer-токен для запросов внутри действия
     * @param action действие
     * @throws IllegalArgumentException если токен пуст
     */
    public static void run(String token, Runnable action) {
        try (Scope scope = use(token)) {
            action.run();
        }
    }

    /**
     * Возвращает токен текущего запроса, если скоуп открыт.
     *
     * @return токен скоупа или {@code null}, если скоуп не открывался
     */
    public static String currentToken() {
        Deque<String> stack = SCOPED_TOKENS.get();
        return (stack == null || stack.isEmpty()) ? null : stack.peek();
    }

    /**
     * Возвращает {@code true}, если в текущем потоке открыт хотя бы один скоуп токена.
     *
     * @return наличие токена текущего запроса
     */
    public static boolean hasScopedToken() {
        return currentToken() != null;
    }

    /**
     * Полностью снимает скоупы токена в текущем потоке. Нужно в обработчиках, которые
     * открывают скоуп вне блока {@code try}-with-resources (фильтры, интерцепторы Servlet).
     */
    public static void clear() {
        SCOPED_TOKENS.remove();
    }

    /**
     * Проверяет, что токен не пустой, и возвращает его без изменений.
     *
     * @param token проверяемый токен
     * @param subject название для сообщения об ошибке
     * @return тот же токен
     * @throws IllegalArgumentException если токен {@code null} или состоит из пробелов
     */
    static String requireToken(String token, String subject) {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException(subject + " must be configured (non-blank)");
        }
        return token;
    }

    /**
     * Закрываемый скоуп токена текущего запроса. Закрытие снимает только тот уровень,
     * который открыт этим скоупом, и удаляет {@link ThreadLocal} при опустошении стека.
     */
    public static final class Scope implements AutoCloseable {

        private final Deque<String> stack;
        private boolean closed;

        private Scope(Deque<String> stack) {
            this.stack = stack;
        }

        /**
         * Снимает токен этого скоупа. Повторный вызов игнорируется.
         */
        @Override
        public void close() {
            if (closed) {
                return;
            }
            closed = true;
            stack.pop();
            if (stack.isEmpty()) {
                SCOPED_TOKENS.remove();
            }
        }

        /**
         * @return описание без значения токена, чтобы {@code toString()} не попадал в логи
         */
        @Override
        public String toString() {
            return "TinkoffRequestTokens.Scope(active=" + !closed + ", depth=" + stack.size() + ")";
        }
    }
}
