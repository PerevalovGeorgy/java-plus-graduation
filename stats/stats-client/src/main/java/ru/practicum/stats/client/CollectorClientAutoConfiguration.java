package ru.practicum.stats.client;

import net.devh.boot.grpc.client.channelfactory.GrpcChannelFactory;
import net.devh.boot.grpc.client.nameresolver.NameResolverRegistration;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Lazy;
import ru.practicum.ewm.stats.proto.UserActionControllerGrpc;


@AutoConfiguration
@ConditionalOnProperty(prefix = "grpc.client.collector", name = "address")
public class CollectorClientAutoConfiguration {

    @Bean
    @Lazy
    @ConditionalOnMissingBean
    public CollectorClient collectorClient(GrpcChannelFactory grpcChannelFactory,
                                           NameResolverRegistration nameResolverRegistration) {
       return new CollectorClient(UserActionControllerGrpc.newBlockingStub(
                grpcChannelFactory.createChannel("collector")));
    }
}
