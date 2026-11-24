package is.toxic.tbank.sdk.proto;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.grpc.client.ImportGrpcClients;
import ru.tinkoff.piapi.contract.v1.InstrumentsServiceGrpc;

/**
 * Автоконфигурация gRPC-клиентов сервиса {@code InstrumentsService} — карточки инструментов,
 * их параметры и история.
 *
 * <p>Регистрирует все стабы {@link InstrumentsServiceGrpc} (асинхронный, блокирующий, блокирующий V2
 * и future) как бины Spring на gRPC-канале с именем {@code t-bank}.
 *
 * <p>Адрес канала берётся из свойства {@code spring.grpc.client.channel.t-bank.target}. Если оно
 * не задано, SDK подставляет адрес, вычисленный по {@code platforms.t-bank.mode} или
 * {@code platforms.t-bank.url} (см.
 * {@link is.toxic.tbank.sdk.config.TinkoffGrpcChannelDefaultsPostProcessor}).
 *
 * <p>Автоконфигурация регистрируется через
 * {@code META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports}
 * и отключается свойством {@code spring.autoconfigure.exclude}.
 *
 * @see is.toxic.tbank.sdk.config.TinkoffProperties
 */
@AutoConfiguration
@ImportGrpcClients(
    target = "t-bank",
    types = {
        InstrumentsServiceGrpc.InstrumentsServiceStub.class,
        InstrumentsServiceGrpc.InstrumentsServiceBlockingV2Stub.class,
        InstrumentsServiceGrpc.InstrumentsServiceBlockingStub.class,
        InstrumentsServiceGrpc.InstrumentsServiceFutureStub.class
    }
)
public class InstrumentsServiceGrpcClientsConfig {
}
