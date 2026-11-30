package com.clausify.user.reset;

import org.springframework.context.annotation.Profile;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Component;

/** Sends through the SMTP relay configured by {@code spring.mail.*} (Brevo in production). */
@Component
@Profile("prod")
public class SmtpEmailSender implements EmailSender {

    private final JavaMailSender mailSender;
    private final PasswordResetProperties properties;

    public SmtpEmailSender(JavaMailSender mailSender, PasswordResetProperties properties) {
        this.mailSender = mailSender;
        this.properties = properties;
        // Unset MAIL_USERNAME or MAIL_PASSWORD arrive as literal "${...}"; fail the deploy instead of every send.
        if (mailSender instanceof JavaMailSenderImpl impl && (unset(impl.getUsername()) || unset(impl.getPassword()))) {
            throw new IllegalStateException("MAIL_USERNAME and MAIL_PASSWORD must be set for the prod profile.");
        }
    }

    private static boolean unset(String value) {
        return value == null || value.isBlank() || value.contains("${");
    }

    @Override
    public void send(String to, String subject, String body) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(properties.mailFrom());
        message.setTo(to);
        message.setSubject(subject);
        message.setText(body);
        mailSender.send(message);
    }
}
