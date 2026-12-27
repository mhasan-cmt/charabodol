package com.plantswap.common.realtime;

import java.util.Collection;
import java.util.UUID;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Pushes to every STOMP session of a user ({@code /user/{publicId}/queue/...}), only after the
 * transaction commits so clients never see data that was rolled back. All tabs/devices of a user
 * get the frame (EC24). ponytail: in-memory broker, one instance — swap in the Redis relay to scale out.
 */
@Component
public class Push {

    public static final String MESSAGES = "/queue/messages";
    public static final String DEALS = "/queue/deals";
    public static final String ERRORS = "/queue/errors";
    public static final String NOTIFICATIONS = "/queue/notifications";

    private final SimpMessagingTemplate stomp;

    public Push(SimpMessagingTemplate stomp) {
        this.stomp = stomp;
    }

    public void afterCommit(Collection<UUID> users, String destination, Object payload) {
        Runnable send = () -> users.forEach(u -> stomp.convertAndSendToUser(u.toString(), destination, payload));
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            send.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                send.run();
            }
        });
    }

    /** Immediate, for errors answering a STOMP frame (nothing to wait for). */
    public void now(UUID user, String destination, Object payload) {
        stomp.convertAndSendToUser(user.toString(), destination, payload);
    }
}
