package ru.practicum.stats.client;

import io.grpc.ManagedChannel;
import io.grpc.Server;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.StreamObserver;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.practicum.ewm.stats.proto.InteractionsCountRequestProto;
import ru.practicum.ewm.stats.proto.RecommendationsControllerGrpc;
import ru.practicum.ewm.stats.proto.RecommendedEventProto;
import ru.practicum.ewm.stats.proto.SimilarEventsRequestProto;
import ru.practicum.ewm.stats.proto.UserRecommendationsRequestProto;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Проверяет маппинг gRPC-ответов анализатора в доменные объекты клиента.
 */
class AnalyzerClientTest {

    private final List<InteractionsCountRequestProto> countRequests = new CopyOnWriteArrayList<>();
    private final List<UserRecommendationsRequestProto> userRequests = new CopyOnWriteArrayList<>();
    private final List<SimilarEventsRequestProto> similarRequests = new CopyOnWriteArrayList<>();

    private Server server;
    private ManagedChannel channel;
    private AnalyzerClient client;

    @BeforeEach
    void setUp() throws IOException {
        String serverName = "analyzer-" + UUID.randomUUID();
        server = InProcessServerBuilder.forName(serverName)
                .directExecutor()
                .addService(new RecommendationsControllerGrpc.RecommendationsControllerImplBase() {
                    @Override
                    public void getInteractionsCount(InteractionsCountRequestProto request,
                                                     StreamObserver<RecommendedEventProto> observer) {
                        countRequests.add(request);
                        request.getEventIdList().forEach(eventId -> observer.onNext(
                                RecommendedEventProto.newBuilder()
                                        .setEventId(eventId)
                                        .setScore(eventId * 0.5)
                                        .build()));
                        observer.onCompleted();
                    }

                    @Override
                    public void getRecommendationsForUser(UserRecommendationsRequestProto request,
                                                          StreamObserver<RecommendedEventProto> observer) {
                        userRequests.add(request);
                        observer.onNext(RecommendedEventProto.newBuilder().setEventId(100L).setScore(4.2).build());
                        observer.onNext(RecommendedEventProto.newBuilder().setEventId(200L).setScore(4.1).build());
                        observer.onCompleted();
                    }

                    @Override
                    public void getSimilarEvents(SimilarEventsRequestProto request,
                                                 StreamObserver<RecommendedEventProto> observer) {
                        similarRequests.add(request);
                        observer.onNext(RecommendedEventProto.newBuilder().setEventId(7L).setScore(0.75).build());
                        observer.onCompleted();
                    }
                })
                .build()
                .start();
        channel = InProcessChannelBuilder.forName(serverName).directExecutor().build();
        client = new AnalyzerClient(RecommendationsControllerGrpc.newBlockingStub(channel));
    }

    @AfterEach
    void tearDown() throws InterruptedException {
        channel.shutdownNow();
        server.shutdownNow();
        server.awaitTermination();
    }

    @Test
    void shouldReturnInteractionCounts() {
        Map<Long, Double> counts = client.getInteractionsCount(List.of(2L, 4L));

        assertThat(counts).containsExactlyInAnyOrderEntriesOf(Map.of(2L, 1.0, 4L, 2.0));
        assertThat(countRequests).singleElement()
                .satisfies(request -> assertThat(request.getEventIdList()).containsExactly(2L, 4L));
    }

    @Test
    void shouldReturnEmptyCountsForEmptyRequest() {
        assertThat(client.getInteractionsCount(List.of())).isEmpty();
        assertThat(countRequests).isEmpty();
    }

    @Test
    void shouldReturnUserRecommendationsInOrder() {
        List<RecommendedEvent> recommendations = client.getRecommendationsForUser(42L, 2);

        assertThat(recommendations).containsExactly(
                new RecommendedEvent(100L, 4.2),
                new RecommendedEvent(200L, 4.1));
        assertThat(userRequests).singleElement()
                .satisfies(request -> {
                    assertThat(request.getUserId()).isEqualTo(42L);
                    assertThat(request.getMaxResults()).isEqualTo(2);
                });
    }

    @Test
    void shouldReturnSimilarEvents() {
        List<RecommendedEvent> similar = client.getSimilarEvents(11L, 42L, 5);

        assertThat(similar).containsExactly(new RecommendedEvent(7L, 0.75));
        assertThat(similarRequests).singleElement()
                .satisfies(request -> {
                    assertThat(request.getEventId()).isEqualTo(11L);
                    assertThat(request.getUserId()).isEqualTo(42L);
                    assertThat(request.getMaxResults()).isEqualTo(5);
                });
    }
}
