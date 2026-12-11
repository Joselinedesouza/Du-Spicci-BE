package it.duspicci.service;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.UUID;

@Service
public class PasswordResetMailService {
    private final JavaMailSender sender;
    private final String delivery;
    private final String from;
    private final Path previewDirectory;
    private final MailjetEmailSender mailjet;

    public PasswordResetMailService(
            ObjectProvider<JavaMailSender> sender,
            @Value("${app.password-reset.delivery:preview}") String delivery,
            @Value("${app.password-reset.from:noreply@duspicci.local}") String from,
            @Value("${app.password-reset.preview-directory:.tools/mail-preview}")
                    String previewDirectory,
            MailjetEmailSender mailjet) {
        this.sender = sender.getIfAvailable();
        this.delivery = delivery;
        this.from = from;
        this.previewDirectory = Path.of(previewDirectory);
        this.mailjet = mailjet;
        if (!delivery.equals("preview")
                && !delivery.equals("smtp")
                && !delivery.equals("mailjet")) {
            throw new IllegalArgumentException(
                    "RESET_DELIVERY deve essere preview, smtp oppure mailjet.");
        }
        if (delivery.equals("smtp") && this.sender == null) {
            throw new IllegalStateException(
                    "Configura MAIL_HOST per inviare le email di recupero.");
        }
        if (delivery.equals("mailjet") && !mailjet.configured()) {
            throw new IllegalStateException(
                    "Configura MAILJET_API_KEY e MAILJET_SECRET_KEY nel servizio online.");
        }
    }

    public void send(String recipient, String link) {
        var text =
                "Hai chiesto di cambiare la password di DU' SPICCI.\n\n"
                        + "Apri questo link entro 30 minuti:\n"
                        + link
                        + "\n\n"
                        + "Il link funziona una sola volta. Se non hai fatto tu la richiesta,"
                        + " ignora questa email.\n"
                        + "La tua password rimane invariata finché non ne scegli una nuova.\n";

        if (delivery.equals("preview")) {
            savePreview(recipient, text);
            return;
        }
        if (delivery.equals("mailjet")) {
            mailjet.send(from, recipient, "DU' SPICCI - Recupera la password", text);
            return;
        }
        var message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(recipient);
        message.setSubject("DU' SPICCI - Recupera la password");
        message.setText(text);
        sender.send(message);
    }

    private void savePreview(String recipient, String text) {
        // Solo per sviluppo: nessun endpoint pubblico espone queste email.
        try {
            Files.createDirectories(previewDirectory);
            Files.writeString(
                    previewDirectory.resolve(UUID.randomUUID() + ".txt"),
                    "A: " + recipient + "\n\n" + text,
                    StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE_NEW);
        } catch (IOException exception) {
            throw new IllegalStateException("Impossibile salvare l'anteprima dell'email.");
        }
    }
}
