package com.clausify.user.reset;

import org.springframework.context.annotation.Profile;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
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
