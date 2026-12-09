package com.myf.auth.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
public class PasswordResetEmailService {
    private static final Logger LOGGER = LoggerFactory.getLogger(PasswordResetEmailService.class);
    private final JavaMailSender mailSender;
    private final String senderAddress;

    public PasswordResetEmailService(JavaMailSender mailSender,
                                     @Value("${spring.mail.username:}") String senderAddress) {
        this.mailSender = mailSender;
        this.senderAddress = senderAddress;
    }

    @Async
    public void enviarCodigo(String correo, String codigo) {
        if (senderAddress.isBlank()) {
            LOGGER.error("No se pudo enviar el código de recuperación: MAIL_USERNAME no está configurado.");
            return;
        }

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(senderAddress);
        message.setTo(correo);
        message.setSubject("Código para recuperar tu contraseña - MYF Perfumes");
        message.setText("Tu código de recuperación es: " + codigo
                + "\n\nEl código vence en 10 minutos y solo puede utilizarse una vez."
                + "\n\nSi no solicitaste este cambio, puedes ignorar este mensaje.");

        try {
            mailSender.send(message);
        } catch (MailException exception) {
            LOGGER.error("No se pudo enviar un correo de recuperación. Revisa la configuración SMTP.", exception);
        }
    }
}
