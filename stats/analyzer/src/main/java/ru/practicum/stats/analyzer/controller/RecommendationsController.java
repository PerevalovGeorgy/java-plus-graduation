package ru.practicum.stats.analyzer.controller;

import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.devh.boot.grpc.server.service.GrpcService;
import ru.practicum.ewm.stats.proto.InteractionsCountRequestProto;
import ru.practicum.ewm.stats.proto.RecommendationsControllerGrpc;
import ru.practicum.ewm.stats.proto.RecommendedEventProto;
import ru.practicum.ewm.stats.proto.SimilarEventsRequestProto;
import ru.practicum.ewm.stats.proto.UserRecommendationsRequestProto;
import ru.practicum.stats.analyzer.model.RecommendedEvent;
import ru.practicum.stats.analyzer.service.RecommendationService;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * gRPC-точка входа анализатора: рейтинги событий, похожие события и рекомендации.
 */
@GrpcService
@RequiredArgsConstructor
@Slf4j
public class RecommendationsController extends RecommendationsControllerGrpc.RecommendationsControllerImplBase {

    private final RecommendationService recommendationService;

    @Override
    public void getRecommendationsForUser(UserRecommendationsRequestProto request,
                                          StreamObserver<RecommendedEventProto> responseObserver) {
        log.debug("EWM: gRPC GetRecommendationsForUser | userId={}, maxResults={}",
                request.getUserId(), request.getMaxResults());
        execute(responseObserver, () -> recommendationService.getRecommendationsForUser(
                request.getUserId(), request.getMaxResults()));
    }

    @Override
    public void getSimilarEvents(SimilarEventsRequestProto request,
                                 StreamObserver<RecommendedEventProto> responseObserver) {
        log.debug("EWM: gRPC GetSimilarEvents | eventId={}, userId={}, maxResults={}",
                request.getEventId(), request.getUserId(), request.getMaxResults());
        execute(responseObserver, () -> recommendationService.getSimilarEvents(
                request.getEventId(), request.getUserId(), request.getMaxResults()));
    }

    @Override
    public void getInteractionsCount(InteractionsCountRequestProto request,
                                     StreamObserver<RecommendedEventProto> responseObserver) {
        log.debug("EWM: gRPC GetInteractionsCount | eventIds={}", request.getEventIdList());
        try {
            Map<Long, Double> ratings = recommendationService.getInteractionsCount(request.getEventIdList());
            ratings.forEach((eventId, rating) -> responseObserver.onNext(RecommendedEventProto.newBuilder()
                    .setEventId(eventId)
                    .setScore(rating)
                    .build()));
            responseObserver.onCompleted();
        } catch (RuntimeException exception) {
            fail(responseObserver, exception);
        }
    }

    private void execute(StreamObserver<RecommendedEventProto> responseObserver,
                         Supplier<List<RecommendedEvent>> supplier) {
        try {
            Collection<RecommendedEvent> events = supplier.get();
            events.forEach(event -> responseObserver.onNext(RecommendedEventProto.newBuilder()
                    .setEventId(event.eventId())
                    .setScore(event.score())
                    .build()));
            responseObserver.onCompleted();
        } catch (RuntimeException exception) {
            fail(responseObserver, exception);
        }
    }

    private void fail(StreamObserver<RecommendedEventProto> responseObserver, RuntimeException exception) {
        log.error("Unable to process analyzer request", exception);
        responseObserver.onError(Status.INTERNAL
                .withDescription("Unable to process analyzer request")
                .withCause(exception)
                .asRuntimeException());
    }
}
