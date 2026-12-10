package com.api.mgi_b.controller;

import com.api.mgi_b.dto.CrearUsuarioRequest;
import com.api.mgi_b.entity.*;
import com.api.mgi_b.repository.*;
import com.api.mgi_b.service.AuditoriaService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class UsuarioController {

    private final UsuarioRepository usuarioRepository;
    private final EmpleadoRepository empleadoRepository;
    private final RolRepository rolRepository;
    private final BitacoraAuditoriaRepository bitacoraRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditoriaService auditoriaService;

    @GetMapping("/usuarios")
    public ResponseEntity<List<Usuario>> listarUsuarios() {
        return ResponseEntity.ok(usuarioRepository.findAll());
    }

    @PostMapping("/usuarios")
    @Transactional
    public ResponseEntity<Usuario> crearUsuario(
            @Valid @RequestBody CrearUsuarioRequest req,
            Authentication auth,
            HttpServletRequest httpReq) {

        if (usuarioRepository.existsByCorreo(req.getCorreo())) {
            throw new RuntimeException("El correo ya está registrado");
        }
        if (empleadoRepository.existsByDni(req.getDni())) {
            throw new RuntimeException("Ya existe un empleado con DNI " + req.getDni());
        }

        Rol rol = rolRepository.findById(req.getIdRol())
                .orElseThrow(() -> new RuntimeException("Rol no encontrado"));

        Empleado emp = empleadoRepository.save(Empleado.builder()
                .nombres(req.getNombres())
                .apellidos(req.getApellidos())
                .dni(req.getDni())
                .cargo(req.getCargo())
                .telefono(req.getTelefono())
                .correoCorporativo(req.getCorreo())
                .estado(true)
                .build());

        Usuario nuevo = usuarioRepository.save(Usuario.builder()
                .empleado(emp)
                .rol(rol)
                .correo(req.getCorreo())
                .passwordHash(passwordEncoder.encode(req.getPassword()))
                .requiereCambioPassword(true)
                .estado(true)
                .build());

        Usuario admin = usuarioRepository.findByCorreoAndEstadoTrue(auth.getName()).orElse(null);
        auditoriaService.registrar(
                admin,
                BitacoraAuditoria.AccionAuditoria.INSERT,
                "usuario",
                nuevo.getIdUsuario().toString(),
                "Creación de usuario " + nuevo.getCorreo() + " con rol " + rol.getNombre(),
                httpReq);

        return ResponseEntity.status(HttpStatus.CREATED).body(nuevo);
    }

    @PutMapping("/usuarios/{id}/estado")
    public ResponseEntity<Usuario> cambiarEstado(
            @PathVariable Long id,
            @RequestBody Map<String, Boolean> body,
            Authentication auth,
            HttpServletRequest httpReq) {

        Usuario u = usuarioRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Usuario no encontrado"));
        boolean activo = body.get("estado");
        u.setEstado(activo);
        if (u.getEmpleado() != null){
        u.getEmpleado().setEstado(activo);
        }
        usuarioRepository.save(u);

        Usuario admin = usuarioRepository.findByCorreoAndEstadoTrue(auth.getName()).orElse(null);
        auditoriaService.registrar(
                admin,
                BitacoraAuditoria.AccionAuditoria.UPDATE,
                "usuario",
                u.getIdUsuario().toString(),
                "Estado actualizado a " + (activo ? "ACTIVO" : "INACTIVO"),
                httpReq);

        return ResponseEntity.ok(u);
    }

    @GetMapping("/roles")
    public ResponseEntity<List<Rol>> listarRoles() {
        return ResponseEntity.ok(rolRepository.findAll());
    }

    @GetMapping("/empleados")
    public ResponseEntity<List<Empleado>> listarEmpleadosActivos() {
        return ResponseEntity.ok(empleadoRepository.findByEstadoTrue());
    }

    @GetMapping("/bitacora")
    public ResponseEntity<List<BitacoraAuditoria>> listarBitacora() {
        return ResponseEntity.ok(bitacoraRepository.findTop100ByOrderByFechaHoraDesc());
    }
}
