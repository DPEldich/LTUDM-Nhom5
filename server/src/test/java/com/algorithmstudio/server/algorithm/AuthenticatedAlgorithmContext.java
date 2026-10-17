package com.algorithmstudio.server.algorithm;

import com.algorithmstudio.protocol.crypto.EncryptedChannel;
import com.algorithmstudio.server.auth.UserPrincipal;
import com.algorithmstudio.server.connection.ConnectionContext;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.UUID;

/** Authenticated service-test context with explicit socket cleanup. */
final class AuthenticatedAlgorithmContext implements AutoCloseable {
    final ConnectionContext context;
    private AuthenticatedAlgorithmContext(ConnectionContext context) { this.context = context; }

    static AuthenticatedAlgorithmContext open() {
        Socket accepted = null;
        try (ServerSocket listener = new ServerSocket(0);
             Socket client = new Socket("127.0.0.1", listener.getLocalPort())) {
            accepted = listener.accept();
            UUID session = UUID.randomUUID();
            EncryptedChannel channel = EncryptedChannel.forServer(accepted, session,
                    new byte[32], new byte[32], new byte[4], new byte[4]);
            ConnectionContext context = new ConnectionContext(session, channel, accepted);
            context.setPrincipal(new UserPrincipal(UUID.randomUUID(), "algorithm-test"));
            return new AuthenticatedAlgorithmContext(context);
        } catch (Exception error) {
            if (accepted != null) try { accepted.close(); } catch (Exception closeError) { error.addSuppressed(closeError); }
            throw new IllegalStateException("Cannot create authenticated algorithm test context", error);
        }
    }

    @Override public void close() { context.closeQuietly(); }
}
