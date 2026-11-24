package is.toxic.tbank.sdk.proto;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Проверяет контракт канала gRPC: свойство {@code spring.grpc.client.channel.t-bank.target}
 * со статическим адресом корректно обрабатывается автоконфигурацией Spring gRPC.
 *
 * @see is.toxic.tbank.sdk.config.TinkoffGrpcChannelDefaultsPostProcessor
 */
class GrpcChannelContractTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withPropertyValues(
                    "spring.grpc.client.channel.t-bank.target=static://invest-public-api.tinkoff.ru:443"
            );

    @Test
    void grpcChannelConfigured() {
        contextRunner.run(context -> assertThat(context).hasNotFailed());
    }
}
