package com.api.mgi_b.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;

@Service
@Slf4j
public class EmailService {

    @Value("${brevo.api.key:}")
    private String apiKey;

    @Value("${brevo.sender.email:}")
    private String senderEmail;

    @Value("${brevo.sender.name:MGI S.A.C.}")
    private String senderName;

    private final RestTemplate restTemplate = new RestTemplate();
    private static final String BREVO_URL = "https://api.brevo.com/v3/smtp/email";

    public void enviarCodigoVerificacion(String correoDestino, String nombreCliente, String codigo) {
        String asunto = "Código de verificación de cuenta - MGI S.A.C.";
        String html = """
                <div style="font-family: Arial, sans-serif; max-width: 520px; margin: auto; border: 1px solid #e2e8f0; border-radius: 8px; padding: 24px;">
                  <h2 style="color: #0f3d7a; margin-top: 0;">Mantenimiento y Gestión Industrial S.A.C.</h2>
                  <p>Hola <strong>%s</strong>,</p>
                  <p>Para verificar que tu correo electrónico existe y completar tu registro en nuestro Portal de Clientes, ingresa el siguiente código de verificación:</p>
                  <div style="background: #eef6ff; border-left: 4px solid #0284c7; padding: 14px; font-size: 26px; font-weight: bold; letter-spacing: 6px; text-align: center; color: #0f3d7a; margin: 20px 0;">
                    %s
                  </div>
                  <p style="color: #64748b; font-size: 13px;">Este código tiene una validez de 10 minutos. Si no solicitaste este registro, ignora este mensaje.</p>
                </div>
                """.formatted(nombreCliente != null ? nombreCliente : "Cliente", codigo);

        enviarCorreo(correoDestino, nombreCliente, asunto, html);
    }

    public void enviarConfirmacionRegistro(String correoDestino, String nombreCliente) {
        String asunto = "Bienvenido al Portal de Clientes - MGI S.A.C.";
        String html = """
                <div style="font-family: Arial, sans-serif; max-width: 520px; margin: auto; border: 1px solid #e2e8f0; border-radius: 8px; padding: 24px;">
                  <h2 style="color: #0f3d7a; margin-top: 0;">¡Cuenta activada correctamente!</h2>
                  <p>Hola <strong>%s</strong>,</p>
                  <p>Tu cuenta de cliente en <strong>Mantenimiento y Gestión Industrial S.A.C.</strong> ha sido creada con éxito.</p>
                  <p>Ya puedes iniciar sesión con tu correo <strong>%s</strong> para consultar nuestro catálogo de servicios y equipos, registrar solicitudes y confirmar la conformidad de tus órdenes.</p>
                </div>
                """.formatted(nombreCliente, correoDestino);

        enviarCorreo(correoDestino, nombreCliente, asunto, html);
    }

    public void enviarNotificacionFinServicio(String correoDestino, String nombreCliente, String numeroOrden, String nombreServicio) {
        String asunto = "Servicio Finalizado (" + numeroOrden + ") - MGI S.A.C.";
        String html = """
                <div style="font-family: Arial, sans-serif; max-width: 520px; margin: auto; border: 1px solid #e2e8f0; border-radius: 8px; padding: 24px;">
                  <h2 style="color: #0f3d7a; margin-top: 0;">Notificación de Fin de Servicio</h2>
                  <p>Estimado(a) <strong>%s</strong>,</p>
                  <p>Te informamos que la orden de servicio <strong>%s</strong> correspondiente a <strong>%s</strong> ha sido concluida por nuestro equipo técnico.</p>
                  <p>Por favor, ingresa al <strong>Portal de Clientes</strong> en la sección <em>Mis Órdenes y Conformidad</em> para revisar el trabajo realizado y registrar tu visto bueno.</p>
                </div>
                """.formatted(nombreCliente, numeroOrden, nombreServicio);

        enviarCorreo(correoDestino, nombreCliente, asunto, html);
    }

    public void enviarTokenRecuperacion(String correoDestino, String token) {
        String asunto = "Recuperación de contraseña - MGI S.A.C.";
        String html = """
                <div style="font-family: Arial, sans-serif; max-width: 520px; margin: auto; border: 1px solid #e2e8f0; border-radius: 8px; padding: 24px;">
                  <h2 style="color: #0f3d7a; margin-top: 0;">Restablecimiento de Contraseña</h2>
                  <p>Hemos recibido una solicitud para restablecer la contraseña de tu cuenta.</p>
                  <p>Utiliza el siguiente código de verificación en la pantalla de recuperación:</p>
                  <div style="background: #fef9c3; border-left: 4px solid #eab308; padding: 14px; font-size: 20px; font-weight: bold; text-align: center; color: #1e293b; margin: 20px 0;">
                    %s
                  </div>
                  <p style="color: #64748b; font-size: 13px;">Si no realizaste esta solicitud, puedes ignorar este correo.</p>
                </div>
                """.formatted(token);

        enviarCorreo(correoDestino, correoDestino, asunto, html);
    }

    private void enviarCorreo(String toEmail, String toName, String subject, String htmlContent) {
        if (apiKey == null || apiKey.isBlank() || senderEmail == null || senderEmail.isBlank()) {
            log.warn("Brevo no configurado. Correo simulado para {}: {} -> {}", toEmail, subject, htmlContent);
            return;
        }

        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("api-key", apiKey);

            Map<String, Object> body = Map.of(
                    "sender", Map.of("name", senderName, "email", senderEmail),
                    "to", List.of(Map.of("email", toEmail, "name", toName != null ? toName : toEmail)),
                    "subject", subject,
                    "htmlContent", htmlContent
            );

            var request = new HttpEntity<>(body, headers);
            restTemplate.postForEntity(BREVO_URL, request, String.class);
            log.info("Correo enviado via Brevo a {}", toEmail);
        } catch (Exception e) {
            log.error("Error al enviar correo via Brevo a {}: {}", toEmail, e.getMessage());
            throw new RuntimeException("No se pudo enviar el correo de verificación. Verifica que la dirección sea válida.");
        }
    }
}
