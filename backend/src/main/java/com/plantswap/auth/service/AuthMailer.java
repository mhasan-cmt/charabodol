package com.plantswap.auth.service;

import com.plantswap.auth.domain.OtpPurpose;
import com.plantswap.common.config.AppProperties;
import com.plantswap.user.domain.User;
import java.util.Locale;
import java.util.concurrent.Executor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.MessageSource;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Auth and notification emails, always in the recipient's locale (templates: resources/i18n/mail*.properties).
 * Sent after the transaction commits, off the request thread: SMTP latency neither holds a DB
 * connection nor reveals (EC38) whether an address has an account.
 */
@Component
public class AuthMailer {

    private static final Logger log = LoggerFactory.getLogger(AuthMailer.class);

    private final JavaMailSender mail;
    private final MessageSource messages;
    private final AppProperties app;
    private final Executor executor;

    public AuthMailer(JavaMailSender mail, MessageSource messages, AppProperties app,
            @Qualifier("applicationTaskExecutor") Executor executor) {
        this.mail = mail;
        this.messages = messages;
        this.app = app;
        this.executor = app.mailAsync() ? executor : Runnable::run; // tests read codes synchronously
    }

    public void sendOtp(User user, OtpPurpose purpose, String code) {
        send(user, purpose == OtpPurpose.VERIFY ? "otp.verify" : "otp.reset", code);
    }

    /** EC38: a repeat sign-up gets this email instead of an API error. */
    public void sendAlreadyRegistered(User user) {
        send(user, "registered", app.frontendUrl() + "/" + user.getLocale());
    }

    /**
     * Any templated mail ({@code <key>.subject} / {@code <key>.body}); notifications use it too (EC31).
     * Templates get the app name in the recipient's language as {0}; {@code args} follow from {1}.
     */
    public void send(User user, String key, Object... rest) {
        Locale locale = Locale.forLanguageTag(user.getLocale());
        Object[] args = new Object[rest.length + 1];
        args[0] = "bn".equals(user.getLocale()) ? app.nameBn() : app.name();
        System.arraycopy(rest, 0, args, 1, rest.length);
        SimpleMailMessage msg = new SimpleMailMessage();
        // A bare address with no display name is a spam signal; ASCII name keeps the header unencoded.
        msg.setFrom(app.name() + " <" + app.mailFrom() + ">");
        msg.setTo(user.getEmail());
        // Subjects carry user-written text (listing titles, names): never let it start a new header line.
        msg.setSubject(messages.getMessage(key + ".subject", args, locale).replaceAll("[\\r\\n]+", " "));
        msg.setText(messages.getMessage(key + ".body", args, locale));
        Runnable task = () -> {
            try {
                mail.send(msg);
            } catch (RuntimeException e) {
                log.error("Mail '{}' failed", key, e); // user can press "send a new code"
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    executor.execute(task);
                }
            });
        } else {
            executor.execute(task);
        }
    }
}
