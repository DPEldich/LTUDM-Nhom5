package com.algorithmstudio.service.remote;

import com.algorithmstudio.protocol.dto.auth.PingRequestDto;
import com.algorithmstudio.protocol.dto.auth.PingResponseDto;
import com.algorithmstudio.protocol.envelope.OperationType;
import com.algorithmstudio.protocol.envelope.RequestEnvelope;
import com.algorithmstudio.protocol.envelope.ResponseEnvelope;
import com.algorithmstudio.protocol.transport.ClientTransportConfig;
import com.algorithmstudio.server.AlgoVisualServer;
import com.algorithmstudio.server.config.ServerConfig;
import com.algorithmstudio.server.dispatcher.OperationDispatcher;
import com.algorithmstudio.server.security.ServerKeyManager;
import org.junit.jupiter.api.Test;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientRequestCancellationIsolationTest {

    @Test
    void cancellingOldFrameRequestKeepsSharedSessionUsable() throws Exception {
        KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance(
                com.algorithmstudio.protocol.crypto.CryptoConstants.RSA_ALGORITHM);
        keyPairGenerator.initialize(com.algorithmstudio.protocol.crypto.CryptoConstants.RSA_KEY_SIZE_BITS);
        KeyPair keyPair = keyPairGenerator.generateKeyPair();
        ServerKeyManager keyManager = new ServerKeyManager(
                "request_cancellation_isolation", keyPair.getPrivate(), keyPair.getPublic());

        OperationDispatcher dispatcher = new OperationDispatcher();
        CountDownLatch firstRequestEntered = new CountDownLatch(1);
        CountDownLatch firstRequestRelease = new CountDownLatch(1);
        AtomicInteger requestCount = new AtomicInteger();
        dispatcher.registerHandler(OperationType.PING, (request, context) -> {
            if (requestCount.getAndIncrement() == 0) {
                firstRequestEntered.countDown();
                try {
                    firstRequestRelease.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new RuntimeException(interrupted);
                }
            }
            return ResponseEnvelope.success(request.getRequestId(), PingResponseDto.ready());
        });

        ServerConfig serverConfig = ServerConfig.ofEphemeral(4, 2, 8);
        try (AlgoVisualServer server = new AlgoVisualServer(serverConfig, keyManager, dispatcher)) {
            server.start();
            ClientSessionCoordinator coordinator = new ClientSessionCoordinator(
                    ClientTransportConfig.of("127.0.0.1", server.getPort(), keyManager.getPublicKeyPin()));
            coordinator.enterTrial();

            try {
                RequestEnvelope<PingRequestDto> firstRequest =
                        RequestEnvelope.of(OperationType.PING, new PingRequestDto());
                var firstFuture = coordinator.<PingResponseDto>send(firstRequest, OperationType.PING);
                assertTrue(firstRequestEntered.await(3, TimeUnit.SECONDS));

                assertTrue(firstFuture.cancel(true));
                firstRequestRelease.countDown();

                RequestEnvelope<PingRequestDto> secondRequest =
                        RequestEnvelope.of(OperationType.PING, new PingRequestDto());
                var secondFuture = coordinator.<PingResponseDto>send(secondRequest, OperationType.PING);
                ResponseEnvelope<PingResponseDto> response = secondFuture.get(3, TimeUnit.SECONDS);

                assertTrue(response.isOk());
                assertEquals(2, requestCount.get());
            } finally {
                firstRequestRelease.countDown();
                coordinator.close();
            }
        }
    }
}
