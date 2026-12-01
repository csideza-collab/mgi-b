package com.api.mgi_b.controller;

import com.api.mgi_b.dto.LoginRequest;
import com.api.mgi_b.dto.LoginResponse;
import com.api.mgi_b.dto.MensajeResponse;
import com.api.mgi_b.entity.BitacoraAuditoria;
import com.api.mgi_b.entity.Usuario;
import com.api.mgi_b.repository.UsuarioRepository;
import com.api.mgi_b.security.JwtUtil;
import com.api.mgi_b.service.AuditoriaService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.UUID;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final UsuarioRepository usuarioRepository;
    private final JwtUtil jwtUtil;
    private final PasswordEncoder passwordEncoder;
    private final AuditoriaService auditoriaService;

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(
            @Valid @RequestBody LoginRequest req,
            HttpServletRequest httpReq) {

        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(req.getCorreo(), req.getPassword()));

        Usuario usuario = usuarioRepository.findByCorreoAndEstadoTrue(req.getCorreo())
                .orElseThrow(() -> new RuntimeException("Usuario inactivo o no encontrado"));

        usuario.setUltimoAcceso(LocalDateTime.now());
        usuarioRepository.save(usuario);

        String token = jwtUtil.generarToken(usuario.getCorreo(), usuario.getRol().getNombre());
        String nombreCompleto = usuario.getEmpleado().getNombres() + " " + usuario.getEmpleado().getApellidos();

        auditoriaService.registrar(
                usuario,
                BitacoraAuditoria.AccionAuditoria.LOGIN,
                "usuario",
                usuario.getIdUsuario().toString(),
                "Inicio de sesión exitoso",
                httpReq);

        return ResponseEntity.ok(LoginResponse.builder()
                .token(token)
                .idUsuario(usuario.getIdUsuario())
                .nombreCompleto(nombreCompleto)
                .correo(usuario.getCorreo())
                .rol(usuario.getRol().getNombre())
                .requiereCambioPassword(usuario.getRequiereCambioPassword())
                .build());
    }

    @PostMapping("/cambiar-password")
    public ResponseEntity<MensajeResponse> cambiarPassword(
            @RequestBody CambioPasswordRequest body,
            Authentication auth,
            HttpServletRequest httpReq) {

        Usuario usuario = usuarioRepository.findByCorreoAndEstadoTrue(auth.getName())
                .orElseThrow(() -> new RuntimeException("Usuario no autenticado"));

        if (!passwordEncoder.matches(body.getPasswordActual(), usuario.getPasswordHash())) {
            throw new RuntimeException("La contraseña actual no es correcta");
        }

        usuario.setPasswordHash(passwordEncoder.encode(body.getPasswordNueva()));
        usuario.setRequiereCambioPassword(false);
        usuarioRepository.save(usuario);

        auditoriaService.registrar(
                usuario,
                BitacoraAuditoria.AccionAuditoria.UPDATE,
                "usuario",
                usuario.getIdUsuario().toString(),
                "Cambio de contraseña de usuario",
                httpReq);

        return ResponseEntity.ok(new MensajeResponse("Contraseña actualizada correctamente"));
    }

    @PostMapping("/recuperar-password")
    public ResponseEntity<MensajeResponse> solicitarRecuperacion(
            @RequestBody RecuperarRequest body,
            HttpServletRequest httpReq) {

        Usuario usuario = usuarioRepository.findByCorreoAndEstadoTrue(body.getCorreo())
                .orElseThrow(() -> new RuntimeException("No existe un usuario activo con ese correo"));

        String token = UUID.randomUUID().toString();
        usuario.setTokenRecuperacion(token);
        usuario.setTokenExpiracion(LocalDateTime.now().plusMinutes(30));
        usuarioRepository.save(usuario);

        auditoriaService.registrar(
                usuario,
                BitacoraAuditoria.AccionAuditoria.RECUPERACION_CLAVE,
                "usuario",
                usuario.getIdUsuario().toString(),
                "Solicitud de token de recuperación de clave",
                httpReq);

        return ResponseEntity.ok(new MensajeResponse(
                "Token de recuperación generado (válido por 30 minutos)", token));
    }

    @PostMapping("/restablecer-password")
    public ResponseEntity<MensajeResponse> restablecerPassword(
            @RequestBody RestablecerRequest body,
            HttpServletRequest httpReq) {

        Usuario usuario = usuarioRepository.findByTokenRecuperacion(body.getToken())
                .orElseThrow(() -> new RuntimeException("Token de recuperación inválido"));

        if (usuario.getTokenExpiracion() == null || usuario.getTokenExpiracion().isBefore(LocalDateTime.now())) {
            throw new RuntimeException("El token de recuperación ha expirado");
        }

        usuario.setPasswordHash(passwordEncoder.encode(body.getNuevaPassword()));
        usuario.setTokenRecuperacion(null);
        usuario.setTokenExpiracion(null);
        usuario.setRequiereCambioPassword(false);
        usuarioRepository.save(usuario);

        auditoriaService.registrar(
                usuario,
                BitacoraAuditoria.AccionAuditoria.RECUPERACION_CLAVE,
                "usuario",
                usuario.getIdUsuario().toString(),
                "Contraseña restablecida mediante token",
                httpReq);

        return ResponseEntity.ok(new MensajeResponse("Contraseña restablecida con éxito"));
    }

    @Data
    public static class CambioPasswordRequest {
        private String passwordActual;
        private String passwordNueva;
    }

    @Data
    public static class RecuperarRequest {
        private String correo;
    }

    @Data
    public static class RestablecerRequest {
        private String token;
        private String nuevaPassword;
    }
}
