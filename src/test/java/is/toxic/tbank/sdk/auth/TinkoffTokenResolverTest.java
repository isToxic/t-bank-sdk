package is.toxic.tbank.sdk.auth;

import is.toxic.tbank.sdk.config.TinkoffProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Правило выбора токена: токен текущего запроса важе дефолтного источника,
 * а дефолтный источник может быть плагинным ({@link TinkoffTokenProvider}).
 */
class TinkoffTokenResolverTest {

    @AfterEach
    void tearDown() {
        TinkoffRequestTokens.clear();
    }

    @Test
    void resolvesDefaultProviderTokenWhenNoRequestToken() {
        TinkoffTokenResolver resolver = new TinkoffTokenResolver(() -> "default-token");

        assertThat(resolver.hasRequestToken()).isFalse();
        assertThat(resolver.resolveToken()).isEqualTo("default-token");
    }

    @Test
    void requestTokenWinsOverDefaultProvider() {
        TinkoffTokenResolver resolver = new TinkoffTokenResolver(() -> "default-token");

        String resolved = TinkoffRequestTokens.call("runtime-token", resolver::resolveToken);

        assertThat(resolved).isEqualTo("runtime-token");
        assertThat(resolver.resolveToken()).isEqualTo("default-token");
    }

    @Test
    void hasRequestTokenReflectsScope() {
        TinkoffTokenResolver resolver = new TinkoffTokenResolver(() -> "default-token");

        try (TinkoffRequestTokens.Scope ignored = TinkoffRequestTokens.use("runtime-token")) {
            assertThat(resolver.hasRequestToken()).isTrue();
        }
        assertThat(resolver.hasRequestToken()).isFalse();
    }

    @Test
    void blankDefaultTokenFailsWithPropertyAddress() {
        TinkoffTokenResolver resolver = new TinkoffTokenResolver(() -> "   ");

        assertThatThrownBy(resolver::resolveToken)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(TinkoffProperties.TOKEN_PROPERTY + " must be configured (non-blank)");
    }

    @Test
    void nullDefaultProviderIsRejected() {
        assertThatThrownBy(() -> new TinkoffTokenResolver(null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void defaultProviderIsAccessibleForAdvancedUses() {
        TinkoffTokenProvider provider = () -> "default-token";
        TinkoffTokenResolver resolver = new TinkoffTokenResolver(provider);

        assertThat(resolver.getDefaultTokenProvider()).isSameAs(provider);
    }

    @Test
    void toStringDoesNotLeakTokenValue() {
        TinkoffTokenResolver resolver = new TinkoffTokenResolver(() -> "super-secret-token");

        assertThat(resolver.toString()).doesNotContain("super-secret-token");
        assertThat(TinkoffRequestTokens.call("super-secret-token", () -> resolver.toString()))
                .doesNotContain("super-secret-token");
    }
}
