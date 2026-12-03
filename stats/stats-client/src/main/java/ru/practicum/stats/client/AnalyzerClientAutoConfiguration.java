package ru.practicum.stats.client;

import net.devh.boot.grpc.client.channelfactory.GrpcChannelFactory;
import net.devh.boot.grpc.client.nameresolver.NameResolverRegistration;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Lazy;
import ru.practicum.ewm.stats.proto.RecommendationsControllerGrpc;

/**
 * Автоконфигурация клиента анализатора: включается, когда в свойствах задан
 * адрес gRPC-канала {@code grpc.client.analyzer.address}.
 * <p>
 * Бин создаётся лениво: gRPC-канал с адресом {@code discovery:///} требует, чтобы провайдер
 * разрешения имён из grpc-spring уже был зарегистрирован. Провайдеры (включая
 * {@code DiscoveryClientResolverFactory} для схемы {@code discovery}) регистрируются
 * в глобальном {@code NameResolverRegistry} только при создании бина
 * {@link NameResolverRegistration}, поэтому он объявлен зависимостью метода:
 * иначе канал создаётся раньше регистрации и падает с ошибкой
 * «Could not find a NameResolverProvider for discovery:///...».
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "grpc.client.analyzer", name = "address")
public class AnalyzerClientAutoConfiguration {

    @Bean
    @Lazy
    @ConditionalOnMissingBean
    public AnalyzerClient analyzerClient(GrpcChannelFactory grpcChannelFactory,
                                         NameResolverRegistration nameResolverRegistration) {
        // Зависимость nameResolverRegistration нужна ради побочного эффекта:
        // её создание регистрирует провайдеры resolve'а имён в NameResolverRegistry.
        return new AnalyzerClient(RecommendationsControllerGrpc.newBlockingStub(
                grpcChannelFactory.createChannel("analyzer")));
    }
}
