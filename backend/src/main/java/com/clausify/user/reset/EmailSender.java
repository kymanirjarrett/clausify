package com.clausify.user.reset;

/**
 * Sends a plain-text email. The only implementation that reaches the outside world is {@link SmtpEmailSender}
 * (prod profile); local runs and tests use {@link LoggingEmailSender}, so they need no email account.
 */
public interface EmailSender {

    void send(String to, String subject, String body);
}
