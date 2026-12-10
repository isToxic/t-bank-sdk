package is.toxic.tbank.sdk.auth;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Семантика скоупа токена текущего запроса: вложенность, восстановление предыдущего
 * токена, изоляция по потокам и отсутствие токена в {@code toString()}.
 */
class TinkoffRequestTokensTest {

    @AfterEach
    void tearDown() {
        TinkoffRequestTokens.clear();
    }

    @Test
    void useMakesTokenVisibleAndCloseRestoresPreviousState() {
        assertThat(TinkoffRequestTokens.hasScopedToken()).isFalse();
        assertThat(TinkoffRequestTokens.currentToken()).isNull();

        try (TinkoffRequestTokens.Scope scope = TinkoffRequestTokens.use("scoped-token")) {
            assertThat(TinkoffRequestTokens.hasScopedToken()).isTrue();
            assertThat(TinkoffRequestTokens.currentToken()).isEqualTo("scoped-token");
        }

        assertThat(TinkoffRequestTokens.hasScopedToken()).isFalse();
        assertThat(TinkoffRequestTokens.currentToken()).isNull();
    }

    @Test
    void nestedScopesStackAndUnwind() {
        try (TinkoffRequestTokens.Scope outer = TinkoffRequestTokens.use("outer-token")) {
            assertThat(TinkoffRequestTokens.currentToken()).isEqualTo("outer-token");
            try (TinkoffRequestTokens.Scope inner = TinkoffRequestTokens.use("inner-token")) {
                assertThat(TinkoffRequestTokens.currentToken()).isEqualTo("inner-token");
            }
            assertThat(TinkoffRequestTokens.currentToken()).isEqualTo("outer-token");
        }
        assertThat(TinkoffRequestTokens.hasScopedToken()).isFalse();
    }

    @Test
    void callReturnsActionResultAndRestoresToken() {
        String result = TinkoffRequestTokens.call("scoped-token", TinkoffRequestTokens::currentToken);

        assertThat(result).isEqualTo("scoped-token");
        assertThat(TinkoffRequestTokens.hasScopedToken()).isFalse();
    }

    @Test
    void runExecutesActionWithToken() {
        AtomicReference<String> seen = new AtomicReference<>();

        TinkoffRequestTokens.run("scoped-token", () -> seen.set(TinkoffRequestTokens.currentToken()));

        assertThat(seen.get()).isEqualTo("scoped-token");
        assertThat(TinkoffRequestTokens.hasScopedToken()).isFalse();
    }

    @Test
    void scopeCloseIsIdempotent() {
        TinkoffRequestTokens.Scope scope = TinkoffRequestTokens.use("scoped-token");
        scope.close();
        scope.close();

        assertThat(TinkoffRequestTokens.hasScopedToken()).isFalse();
    }

    @Test
    void scopedTokenIsNotVisibleFromAnotherThread() throws InterruptedException {
        AtomicReference<String> seenByOtherThread = new AtomicReference<>("unset");

        try (TinkoffRequestTokens.Scope ignored = TinkoffRequestTokens.use("scoped-token")) {
            Thread other = new Thread(() -> seenByOtherThread.set(TinkoffRequestTokens.currentToken()));
            other.start();
            other.join();
        }

        assertThat(seenByOtherThread.get()).isNull();
    }

    @Test
    void blankTokenIsRejectedWithClearMessage() {
        assertThatThrownBy(() -> TinkoffRequestTokens.use(" "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("scoped token must be configured (non-blank)");
        assertThatThrownBy(() -> TinkoffRequestTokens.use(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("scoped token must be configured (non-blank)");
    }

    @Test
    void toStringDoesNotLeakTokenValue() {
        try (TinkoffRequestTokens.Scope scope = TinkoffRequestTokens.use("super-secret-token")) {
            assertThat(scope).hasToString("TinkoffRequestTokens.Scope(active=true, depth=1)");
            assertThat(scope.toString()).doesNotContain("super-secret-token");
        }
    }
}
