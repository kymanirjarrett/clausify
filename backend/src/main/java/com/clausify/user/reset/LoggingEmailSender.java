package com.clausify.user.reset;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Local and test stand-in: writes the email to the console instead of sending it (prints the reset link). Only the
 * {@code local} profile, so a misnamed deployment profile fails to start rather than logging live reset links.
 */
@Component
@Profile("local")
public class LoggingEmailSender implements EmailSender {

    private static final Logger log = LoggerFactory.getLogger(LoggingEmailSender.class);

    @Override
    public void send(String to, String subject, String body) {
        log.info("Email not sent (local profile). Subject: {}\n{}", subject, body);
    }
}
