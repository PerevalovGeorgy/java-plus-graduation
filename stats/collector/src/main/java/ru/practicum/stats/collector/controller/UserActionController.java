package ru.practicum.stats.collector.controller;

import com.google.protobuf.Empty;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.devh.boot.grpc.server.service.GrpcService;
import ru.practicum.ewm.stats.proto.UserActionControllerGrpc;
import ru.practicum.ewm.stats.proto.UserActionProto;
import ru.practicum.stats.collector.mapper.UserActionMapper;
import ru.practicum.stats.collector.service.UserActionProducer;

@GrpcService
@RequiredArgsConstructor
@Slf4j
public class UserActionController extends UserActionControllerGrpc.UserActionControllerImplBase {

    private final UserActionProducer userActionProducer;

    @Override
    public void collectUserAction(UserActionProto request, StreamObserver<Empty> responseObserver) {
        log.debug("EWM: gRPC CollectUserAction | userId={}, eventId={}, action={}",
                request.getUserId(), request.getEventId(), request.getActionType());
        try {
            userActionProducer.send(UserActionMapper.toAvro(request));
        } catch (RuntimeException exception) {
            log.error("Unable to publish user action: {}", request, exception);
            responseObserver.onError(Status.INTERNAL
                    .withDescription("Unable to publish user action")
                    .withCause(exception)
                    .asRuntimeException());
            return;
        }
        responseObserver.onNext(Empty.getDefaultInstance());
        responseObserver.onCompleted();
    }
}

