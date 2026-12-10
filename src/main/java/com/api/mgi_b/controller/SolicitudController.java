package com.api.mgi_b.controller;

import com.api.mgi_b.entity.BitacoraAuditoria;
import com.api.mgi_b.entity.Cliente;
import com.api.mgi_b.entity.Servicio;
import com.api.mgi_b.entity.Solicitud;
import com.api.mgi_b.entity.Usuario;
import com.api.mgi_b.repository.ClienteRepository;
import com.api.mgi_b.repository.ServicioRepository;
import com.api.mgi_b.repository.SolicitudRepository;
import com.api.mgi_b.repository.UsuarioRepository;
import com.api.mgi_b.service.AuditoriaService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.Builder;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/solicitudes")
@RequiredArgsConstructor
public class SolicitudController {

    private final SolicitudRepository solicitudRepository;
    private final ClienteRepository clienteRepository;
    private final ServicioRepository servicioRepository;
    private final UsuarioRepository usuarioRepository;
    private final AuditoriaService auditoriaService;

    @GetMapping
    public List<SolicitudResponse> listar() {
        return solicitudRepository.findAllByOrderByFechaSolicitudDesc()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @GetMapping("/{id}")
    public ResponseEntity<SolicitudResponse> obtenerPorId(@PathVariable Long id) {
        Solicitud solicitud = solicitudRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Solicitud no encontrada"));
        return ResponseEntity.ok(toResponse(solicitud));
    }

    @PostMapping
    @Transactional
    public ResponseEntity<SolicitudResponse> registrar(
            @RequestBody SolicitudRequest req,
            Authentication auth,
            HttpServletRequest httpReq) {

        Cliente cliente = clienteRepository.findById(req.getIdCliente())
                .orElseThrow(() -> new RuntimeException("Cliente no encontrado"));

        Servicio servicio = null;
        if (req.getIdServicioPrincipal() != null) {
            servicio = servicioRepository.findById(req.getIdServicioPrincipal())
                    .orElseThrow(() -> new RuntimeException("Servicio principal no encontrado"));
        }

        Usuario usuario = usuarioRepository.findByCorreoAndEstadoTrue(auth.getName())
                .orElseThrow(() -> new RuntimeException("Usuario no autenticado"));

        long correlativo = solicitudRepository.count() + 1;
        String codigo = String.format("SOL-%04d", correlativo);

        Solicitud nueva = solicitudRepository.save(Solicitud.builder()
                .codigoSolicitud(codigo)
                .cliente(cliente)
                .usuarioRegistro(usuario)
                .servicioPrincipal(servicio)
                .tipoSolicitud(req.getTipoSolicitud() != null
                        ? req.getTipoSolicitud()
                        : Solicitud.TipoSolicitud.SERVICIO_TECNICO)
                .descripcionRequerimiento(req.getDescripcionRequerimiento())
                .estado(Solicitud.EstadoSolicitud.PENDIENTE)
                .build());

        auditoriaService.registrar(
                usuario,
                BitacoraAuditoria.AccionAuditoria.INSERT,
                "solicitud",
                nueva.getIdSolicitud().toString(),
                "Registro de solicitud " + codigo + " para cliente " + cliente.getRazonSocialNombre(),
                httpReq);

        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(nueva));
    }

    @GetMapping("/mis-solicitudes")
    public List<SolicitudResponse> listarMisSolicitudes(Authentication auth) {
        Cliente cliente = clienteRepository.findByCorreo(auth.getName())
                .orElseThrow(() -> new RuntimeException("Perfil de cliente no encontrado"));

        return solicitudRepository.findByClienteOrderByFechaSolicitudDesc(cliente)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @PostMapping("/cliente")
    @Transactional
    public ResponseEntity<SolicitudResponse> registrarDesdeCliente(
            @RequestBody SolicitudClienteRequest req,
            Authentication auth,
            HttpServletRequest httpReq) {

        Cliente cliente = clienteRepository.findByCorreo(auth.getName())
                .orElseThrow(() -> new RuntimeException("Perfil de cliente no encontrado"));

        Servicio servicio = null;
        if (req.getIdServicioPrincipal() != null) {
            servicio = servicioRepository.findById(req.getIdServicioPrincipal())
                    .orElseThrow(() -> new RuntimeException("Servicio principal no encontrado"));
        }

        Usuario usuario = usuarioRepository.findByCorreoAndEstadoTrue(auth.getName())
                .orElseThrow(() -> new RuntimeException("Usuario no autenticado"));

        long correlativo = solicitudRepository.count() + 1;
        String codigo = String.format("SOL-%04d", correlativo);

        Solicitud nueva = solicitudRepository.save(Solicitud.builder()
                .codigoSolicitud(codigo)
                .cliente(cliente)
                .usuarioRegistro(usuario)
                .servicioPrincipal(servicio)
                .tipoSolicitud(req.getTipoSolicitud() != null
                        ? req.getTipoSolicitud()
                        : Solicitud.TipoSolicitud.SERVICIO_TECNICO)
                .descripcionRequerimiento(req.getDescripcionRequerimiento())
                .estado(Solicitud.EstadoSolicitud.PENDIENTE)
                .build());

        auditoriaService.registrar(
                usuario,
                BitacoraAuditoria.AccionAuditoria.INSERT,
                "solicitud",
                nueva.getIdSolicitud().toString(),
                "Solicitud " + codigo + " registrada por cliente " + cliente.getRazonSocialNombre(),
                httpReq);

        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(nueva));
    }

    @PutMapping("/{id}/estado")
    @Transactional
    public ResponseEntity<SolicitudResponse> cambiarEstado(
            @PathVariable Long id,
            @RequestBody EstadoSolicitudRequest body,
            Authentication auth,
            HttpServletRequest httpReq) {

        Solicitud solicitud = solicitudRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Solicitud no encontrada"));

        solicitud.setEstado(body.getEstado());
        solicitudRepository.save(solicitud);

        Usuario usuario = usuarioRepository.findByCorreoAndEstadoTrue(auth.getName()).orElse(null);
        auditoriaService.registrar(
                usuario,
                BitacoraAuditoria.AccionAuditoria.UPDATE,
                "solicitud",
                solicitud.getIdSolicitud().toString(),
                "Estado de solicitud " + solicitud.getCodigoSolicitud() + " actualizado a " + body.getEstado(),
                httpReq);

        return ResponseEntity.ok(toResponse(solicitud));
    }

    private SolicitudResponse toResponse(Solicitud s) {
        String nombreRegistro = s.getUsuarioRegistro() != null && s.getUsuarioRegistro().getEmpleado() != null
                ? s.getUsuarioRegistro().getEmpleado().getNombres() + " " + s.getUsuarioRegistro().getEmpleado().getApellidos()
                : "";

        return SolicitudResponse.builder()
                .idSolicitud(s.getIdSolicitud())
                .codigoSolicitud(s.getCodigoSolicitud())
                .idCliente(s.getCliente().getIdCliente())
                .clienteNombre(s.getCliente().getRazonSocialNombre())
                .clienteDocumento(s.getCliente().getNumeroDocumento())
                .idServicioPrincipal(s.getServicioPrincipal() != null ? s.getServicioPrincipal().getIdServicio() : null)
                .servicioNombre(s.getServicioPrincipal() != null ? s.getServicioPrincipal().getNombre() : null)
                .tipoSolicitud(s.getTipoSolicitud())
                .descripcionRequerimiento(s.getDescripcionRequerimiento())
                .fechaSolicitud(s.getFechaSolicitud())
                .estado(s.getEstado())
                .registradoPor(nombreRegistro)
                .build();
    }

    @Data
    public static class SolicitudRequest {
        private Long idCliente;
        private Long idServicioPrincipal;
        private Solicitud.TipoSolicitud tipoSolicitud;
        private String descripcionRequerimiento;
    }

    @Data
    public static class EstadoSolicitudRequest {
        private Solicitud.EstadoSolicitud estado;
    }

    @Data
    @Builder
    public static class SolicitudResponse {
        private Long idSolicitud;
        private String codigoSolicitud;
        private Long idCliente;
        private String clienteNombre;
        private String clienteDocumento;
        private Long idServicioPrincipal;
        private String servicioNombre;
        private Solicitud.TipoSolicitud tipoSolicitud;
        private String descripcionRequerimiento;
        private LocalDateTime fechaSolicitud;
        private Solicitud.EstadoSolicitud estado;
        private String registradoPor;
    }

    @Data
    public static class SolicitudClienteRequest {
        private Long idServicioPrincipal;
        private Solicitud.TipoSolicitud tipoSolicitud;
        private String descripcionRequerimiento;
    }
}
