package ru.practicum.stats.client;

import ru.practicum.ewm.stats.proto.InteractionsCountRequestProto;
import ru.practicum.ewm.stats.proto.RecommendationsControllerGrpc;
import ru.practicum.ewm.stats.proto.RecommendedEventProto;
import ru.practicum.ewm.stats.proto.SimilarEventsRequestProto;
import ru.practicum.ewm.stats.proto.UserRecommendationsRequestProto;

import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

/**
 * Клиент анализатора: рейтинги событий, похожие события и персональные рекомендации.
 */
public class AnalyzerClient {

    private final RecommendationsControllerGrpc.RecommendationsControllerBlockingStub stub;

    public AnalyzerClient(RecommendationsControllerGrpc.RecommendationsControllerBlockingStub stub) {
        this.stub = stub;
    }

    /**
     * Суммарный рейтинг событий: сумма максимальных весов действий пользователей.
     */
    public Map<Long, Double> getInteractionsCount(Collection<Long> eventIds) {
        if (eventIds == null || eventIds.isEmpty()) {
            return Map.of();
        }

        InteractionsCountRequestProto request = InteractionsCountRequestProto.newBuilder()
                .addAllEventId(eventIds)
                .build();

        return toStream(stub.getInteractionsCount(request))
                .collect(Collectors.toMap(
                        RecommendedEventProto::getEventId,
                        RecommendedEventProto::getScore,
                        (first, second) -> first));
    }

    /**
     * Рекомендации для пользователя, отсортированные по убыванию предсказанного рейтинга.
     */
    public List<RecommendedEvent> getRecommendationsForUser(long userId, int maxResults) {
        UserRecommendationsRequestProto request = UserRecommendationsRequestProto.newBuilder()
                .setUserId(userId)
                .setMaxResults(maxResults)
                .build();

        return toStream(stub.getRecommendationsForUser(request))
                .map(AnalyzerClient::toRecommendedEvent)
                .toList();
    }

    /**
     * События, похожие на заданное, исключая те, с которыми пользователь уже взаимодействовал.
     */
    public List<RecommendedEvent> getSimilarEvents(long eventId, long userId, int maxResults) {
        SimilarEventsRequestProto request = SimilarEventsRequestProto.newBuilder()
                .setEventId(eventId)
                .setUserId(userId)
                .setMaxResults(maxResults)
                .build();

        return toStream(stub.getSimilarEvents(request))
                .map(AnalyzerClient::toRecommendedEvent)
                .toList();
    }

    private static RecommendedEvent toRecommendedEvent(RecommendedEventProto event) {
        return new RecommendedEvent(event.getEventId(), event.getScore());
    }

    private static <T> Stream<T> toStream(Iterator<T> iterator) {
        return StreamSupport.stream(
                Spliterators.spliteratorUnknownSize(iterator, Spliterator.ORDERED), false);
    }
}
