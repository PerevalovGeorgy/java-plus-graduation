package ru.practicum.stats.client;

import com.google.protobuf.Empty;
import io.grpc.ManagedChannel;
import io.grpc.Server;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.StreamObserver;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.practicum.ewm.stats.proto.ActionTypeProto;
import ru.practicum.ewm.stats.proto.UserActionControllerGrpc;
import ru.practicum.ewm.stats.proto.UserActionProto;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

class CollectorClientTest {

    private Server server;
    private ManagedChannel channel;
    private CollectorClient client;
    private final List<UserActionProto> received = new CopyOnWriteArrayList<>();

    @BeforeEach
    void setUp() throws IOException {
        String serverName = "collector-" + UUID.randomUUID();
        server = InProcessServerBuilder.forName(serverName)
                .directExecutor()
                .addService(new UserActionControllerGrpc.UserActionControllerImplBase() {
                    @Override
                    public void collectUserAction(UserActionProto request,
                                                  StreamObserver<Empty> responseObserver) {
                        received.add(request);
                        responseObserver.onNext(Empty.getDefaultInstance());
                        responseObserver.onCompleted();
                    }
                })
                .build()
                .start();
        channel = InProcessChannelBuilder.forName(serverName).directExecutor().build();
        client = new CollectorClient(UserActionControllerGrpc.newBlockingStub(channel));
    }

    @AfterEach
    void tearDown() throws InterruptedException {
        channel.shutdownNow();
        server.shutdownNow();
        server.awaitTermination();
    }

    @Test
    void shouldSendViewAction() {
        client.sendView(1L, 2L);

        assertThat(received).hasSize(1);
        UserActionProto action = received.getFirst();
        assertThat(action.getUserId()).isEqualTo(1L);
        assertThat(action.getEventId()).isEqualTo(2L);
        assertThat(action.getActionType()).isEqualTo(ActionTypeProto.ACTION_VIEW);
    }

    @Test
    void shouldSendRegisterAction() {
        client.sendRegister(3L, 4L);

        assertThat(received).singleElement()
                .satisfies(action -> {
                    assertThat(action.getUserId()).isEqualTo(3L);
                    assertThat(action.getEventId()).isEqualTo(4L);
                    assertThat(action.getActionType()).isEqualTo(ActionTypeProto.ACTION_REGISTER);
                });
    }

    @Test
    void shouldSendLikeActionWithCurrentTimestamp() {
        long before = Instant.now().minusSeconds(1).getEpochSecond();

        client.sendLike(5L, 6L);

        long after = Instant.now().plusSeconds(1).getEpochSecond();
        assertThat(received).singleElement()
                .satisfies(action -> {
                    assertThat(action.getActionType()).isEqualTo(ActionTypeProto.ACTION_LIKE);
                    assertThat(action.getTimestamp().getSeconds()).isBetween(before, after);
                });
    }
}
