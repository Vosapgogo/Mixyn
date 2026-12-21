package com.mixyn.user;

import java.util.Properties;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Component;

import jakarta.annotation.PreDestroy;

/** Mail through Gmail's SMTP server with an App password. */
@Component
public class GmailMailer implements Mailer {

    private static final Logger log = LoggerFactory.getLogger(GmailMailer.class);
    private static final String TIMEOUT_MS = "10000";

    private final String username;
    private final JavaMailSenderImpl sender = new JavaMailSenderImpl();
    private final ExecutorService queue = Executors.newSingleThreadExecutor();

    public GmailMailer(@Value("${mixyn.mail-username:}") String username,
            @Value("${mixyn.mail-password:}") String password) {
        this.username = username.trim();
        sender.setHost("smtp.gmail.com");
        sender.setPort(587);
        sender.setUsername(this.username);
        // Google shows an App password in groups of four; the spaces are not part of it.
        sender.setPassword(password.replace(" ", ""));
        Properties properties = sender.getJavaMailProperties();
        properties.put("mail.smtp.auth", "true");
        properties.put("mail.smtp.starttls.enable", "true");
        properties.put("mail.smtp.starttls.required", "true");
        properties.put("mail.smtp.connectiontimeout", TIMEOUT_MS);
        properties.put("mail.smtp.timeout", TIMEOUT_MS);
        properties.put("mail.smtp.writetimeout", TIMEOUT_MS);
    }

    @Override
    public boolean enabled() {
        return !username.isEmpty() && sender.getPassword() != null && !sender.getPassword().isEmpty();
    }

    @Override
    public void send(String to, String subject, String text) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom("Mixyn <" + username + ">");
        message.setTo(to);
        message.setSubject(subject);
        message.setText(text);
        queue.execute(() -> {
            try {
                sender.send(message);
            } catch (MailException e) { // neither the address nor the code goes into the log
                log.warn("Could not send an email: {}", e.getClass().getSimpleName());
            }
        });
    }

    @PreDestroy
    void stop() {
        queue.shutdown();
    }
}
