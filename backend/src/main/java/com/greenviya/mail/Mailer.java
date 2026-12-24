package com.greenviya.mail;

import com.greenviya.common.AppProperties;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Component;

/** Plain-text email over SMTP. Off unless EMAIL_PROVIDER=smtp with a host and sender address. */
@Component
public class Mailer {
    private static final Logger log = LoggerFactory.getLogger(Mailer.class);
    private final AppProperties.Email config;
    private final JavaMailSenderImpl sender = new JavaMailSenderImpl();

    public Mailer(AppProperties props) {
        this.config = props.email();
        if (!configured()) return;
        sender.setHost(config.host());
        sender.setPort(config.port());
        boolean auth = !config.username().isBlank();
        if (auth) {
            sender.setUsername(config.username());
            sender.setPassword(config.password());
        }
        Properties p = sender.getJavaMailProperties();
        p.put("mail.smtp.auth", String.valueOf(auth));
        p.put("mail.smtp.starttls.enable", String.valueOf(config.tls()));
        p.put("mail.smtp.starttls.required", String.valueOf(config.tls()));
        p.put("mail.smtp.ssl.checkserveridentity", "true");
        p.put("mail.smtp.connectiontimeout", "5000");
        p.put("mail.smtp.timeout", "10000");
    }

    public boolean configured() {
        return "smtp".equalsIgnoreCase(config.provider()) && !config.host().isBlank() && !config.from().isBlank();
    }

    /** Sent in the background so that response times do not reveal whether an address is registered. */
    public void send(String to, String subject, String text) {
        if (!configured()) return;
        var message = new SimpleMailMessage();
        message.setFrom(config.from());
        message.setTo(to);
        message.setSubject(subject);
        message.setText(text);
        CompletableFuture.runAsync(() -> {
            try {
                sender.send(message);
            } catch (RuntimeException e) {
                log.warn("Email delivery failed: {}", e.getClass().getSimpleName());
            }
        });
    }
}
