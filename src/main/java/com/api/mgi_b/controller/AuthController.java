package com.api.mgi_b.controller;

import com.api.mgi_b.dto.LoginRequest;
import com.api.mgi_b.dto.LoginResponse;
import com.api.mgi_b.dto.MensajeResponse;
import com.api.mgi_b.dto.RegistroClienteDTO;
import com.api.mgi_b.entity.BitacoraAuditoria;
import com.api.mgi_b.entity.Cliente;
import com.api.mgi_b.entity.Rol;
import com.api.mgi_b.entity.Usuario;
import com.api.mgi_b.repository.UsuarioRepository;
import com.api.mgi_b.security.JwtUtil;
import com.api.mgi_b.service.AuditoriaService;
import com.api.mgi_b.service.EmailService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.api.mgi_b.repository.ClienteRepository;
import com.api.mgi_b.repository.RolRepository;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final UsuarioRepository usuarioRepository;
    private final RolRepository rolRepository;
    private final ClienteRepository clienteRepository;
    private final JwtUtil jwtUtil;
    private final PasswordEncoder passwordEncoder;
    private final AuditoriaService auditoriaService;

    private final EmailService emailService;

    private record CodigoPendiente(String codigo, LocalDateTime expiracion) {}
    private final Map<String, CodigoPendiente> codigosRegistro = new java.util.concurrent.ConcurrentHashMap<>();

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
        String nombreCompleto;
        if (usuario.getEmpleado() != null) {
            nombreCompleto = usuario.getEmpleado().getNombres() + " " + usuario.getEmpleado().getApellidos();
        } else {
            nombreCompleto = clienteRepository.findByCorreo(usuario.getCorreo())
                    .map(Cliente::getRazonSocialNombre)
                    .orElse(usuario.getCorreo());
        }
        Long idEmpleado = usuario.getEmpleado() != null ? usuario.getEmpleado().getIdEmpleado() : null;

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

    @PostMapping("/enviar-codigo-registro")
    public ResponseEntity<?> enviarCodigoRegistro(@RequestBody RegistroClienteDTO dto) {
        if (dto.getCorreo() == null || dto.getCorreo().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("mensaje", "Ingresa un correo electrónico válido."));
        }

        String correoNormalizado = dto.getCorreo().trim().toLowerCase();
        if (!correoNormalizado.matches("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")) {
            return ResponseEntity.badRequest().body(Map.of("mensaje", "El formato del correo electrónico no es válido."));
        }

        if (usuarioRepository.findByCorreo(correoNormalizado).isPresent()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("mensaje", "Este correo ya se encuentra registrado en el sistema."));
        }

        String codigo = String.valueOf(java.util.concurrent.ThreadLocalRandom.current().nextInt(100000, 1000000));
        codigosRegistro.put(correoNormalizado, new CodigoPendiente(codigo, LocalDateTime.now().plusMinutes(10)));

        emailService.enviarCodigoVerificacion(correoNormalizado, dto.getNombreRazonSocial(), codigo);

        return ResponseEntity.ok(Map.of("mensaje", "Hemos enviado un código de 6 dígitos a " + correoNormalizado));
    }

    @PostMapping("/registro-cliente")
    @Transactional
    public ResponseEntity<?> registrarCliente(@RequestBody RegistroClienteDTO dto) {
        String correoNormalizado = dto.getCorreo().trim().toLowerCase();

        if (usuarioRepository.findByCorreo(correoNormalizado).isPresent()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("mensaje", "El correo ya se encuentra registrado en el sistema."));
        }

        CodigoPendiente pendiente = codigosRegistro.get(correoNormalizado);
        if (pendiente == null || pendiente.expiracion().isBefore(LocalDateTime.now())) {
            return ResponseEntity.badRequest()
                    .body(Map.of("mensaje", "El código de verificación ha expirado o no fue solicitado."));
        }

        String codigoIngresado = dto.getCodigoVerificacion() != null ? dto.getCodigoVerificacion().trim() : "";
        if (!pendiente.codigo().equals(codigoIngresado)) {
            return ResponseEntity.badRequest()
                    .body(Map.of("mensaje", "El código de verificación ingresado es incorrecto."));
        }

        codigosRegistro.remove(correoNormalizado);

        Rol rolCliente = rolRepository.findByNombre("Cliente")
                .orElseThrow(() -> new RuntimeException("No se encontró el rol 'Cliente' en la base de datos."));

        Cliente.TipoDocumento tipoDoc = Cliente.TipoDocumento.valueOf(
                dto.getTipoDocumento().trim().toUpperCase()
        );
        Cliente.TipoPersona tipoPersona = (tipoDoc == Cliente.TipoDocumento.RUC
                && dto.getNumeroDocumento() != null
                && dto.getNumeroDocumento().startsWith("20"))
                ? Cliente.TipoPersona.JURIDICA
                : Cliente.TipoPersona.NATURAL;

        Cliente cliente = clienteRepository.findByNumeroDocumento(dto.getNumeroDocumento().trim())
                .orElseGet(Cliente::new);

        cliente.setTipoPersona(tipoPersona);
        cliente.setTipoDocumento(tipoDoc);
        cliente.setNumeroDocumento(dto.getNumeroDocumento().trim());
        cliente.setRazonSocialNombre(dto.getNombreRazonSocial().trim());
        cliente.setCorreo(correoNormalizado);
        cliente.setTelefono(dto.getTelefono());
        cliente.setDireccion(dto.getDireccion());
        cliente.setEstado(true);
        clienteRepository.save(cliente);

        Usuario usuario = new Usuario();
        usuario.setRol(rolCliente);
        usuario.setCorreo(correoNormalizado);
        usuario.setPasswordHash(passwordEncoder.encode(dto.getPassword()));
        usuario.setRequiereCambioPassword(false);
        usuario.setEstado(true);
        usuarioRepository.save(usuario);

        emailService.enviarConfirmacionRegistro(correoNormalizado, dto.getNombreRazonSocial().trim());

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Map.of("mensaje", "Cuenta verificada y registrada correctamente."));
    }

    @PostMapping("/recuperar-password")
    public ResponseEntity<MensajeResponse> solicitarRecuperacion(
            @RequestBody RecuperarRequest body,
            HttpServletRequest httpReq) {

        Usuario usuario = usuarioRepository.findByCorreoAndEstadoTrue(body.getCorreo())
                .orElseThrow(() -> new RuntimeException("No existe un usuario activo con ese correo"));

        String token = String.valueOf(java.util.concurrent.ThreadLocalRandom.current().nextInt(100000, 1000000));
        usuario.setTokenRecuperacion(token);
        usuario.setTokenExpiracion(LocalDateTime.now().plusMinutes(30));
        usuarioRepository.save(usuario);

        emailService.enviarTokenRecuperacion(usuario.getCorreo(), token);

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
            @Valid @RequestBody RestablecerRequest body,
            HttpServletRequest httpReq) {

        Usuario usuario = usuarioRepository.findByTokenRecuperacion(body.getToken().trim())
                .orElseThrow(() -> new RuntimeException("Token de recuperación inválido"));

        if (usuario.getTokenExpiracion() == null || usuario.getTokenExpiracion().isBefore(LocalDateTime.now())) {
            throw new RuntimeException("El token de recuperación ha expirado");
        }

        usuario.setPasswordHash(passwordEncoder.encode(body.getNuevaPassword().trim()));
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

    @Data
    public static class RestablecerReques {
        @NotBlank(message = "El token es obligatorio")
        private String token;

        @NotBlank(message = "La nueva contraseña no puede estar vacía")
        private String nuevaPassword;
    }
}
