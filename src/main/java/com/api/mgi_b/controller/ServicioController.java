package com.api.mgi_b.controller;

import com.api.mgi_b.entity.BitacoraAuditoria;
import com.api.mgi_b.entity.Servicio;
import com.api.mgi_b.entity.Usuario;
import com.api.mgi_b.repository.ServicioRepository;
import com.api.mgi_b.repository.UsuarioRepository;
import com.api.mgi_b.service.AuditoriaService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/servicios")
@RequiredArgsConstructor
public class ServicioController {

    private final ServicioRepository servicioRepository;
    private final UsuarioRepository usuarioRepository;
    private final AuditoriaService auditoriaService;

    @GetMapping
    public List<Servicio> listar(@RequestParam(defaultValue = "false") boolean soloActivos) {
        return soloActivos ? servicioRepository.findByEstadoTrue() : servicioRepository.findAll();
    }

    @GetMapping("/{id}")
    public ResponseEntity<Servicio> obtenerPorId(@PathVariable Long id) {
        Servicio servicio = servicioRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Servicio no encontrado"));
        return ResponseEntity.ok(servicio);
    }

    @PostMapping
    public ResponseEntity<Servicio> crear(
            @RequestBody Servicio req,
            Authentication auth,
            HttpServletRequest httpReq) {

        req.setIdServicio(null);
        req.setEstado(true);
        Servicio guardado = servicioRepository.save(req);

        registrarAuditoria(auth, BitacoraAuditoria.AccionAuditoria.INSERT,
                guardado.getIdServicio().toString(),
                "Creación de servicio " + guardado.getCodigo() + " - " + guardado.getNombre(), httpReq);

        return ResponseEntity.status(HttpStatus.CREATED).body(guardado);
    }

    @PutMapping("/{id}")
    public ResponseEntity<Servicio> actualizar(
            @PathVariable Long id,
            @RequestBody Servicio req,
            Authentication auth,
            HttpServletRequest httpReq) {

        Servicio existente = servicioRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Servicio no encontrado"));

        existente.setCodigo(req.getCodigo());
        existente.setNombre(req.getNombre());
        existente.setDescripcion(req.getDescripcion());
        existente.setCostoBase(req.getCostoBase());
        existente.setTarifaComercial(req.getTarifaComercial());

        Servicio actualizado = servicioRepository.save(existente);

        registrarAuditoria(auth, BitacoraAuditoria.AccionAuditoria.UPDATE,
                actualizado.getIdServicio().toString(),
                "Actualización de servicio " + actualizado.getCodigo(), httpReq);

        return ResponseEntity.ok(actualizado);
    }

    @PutMapping("/{id}/estado")
    public ResponseEntity<Servicio> cambiarEstado(
            @PathVariable Long id,
            @RequestBody EstadoRequest body,
            Authentication auth,
            HttpServletRequest httpReq) {

        Servicio servicio = servicioRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Servicio no encontrado"));
        servicio.setEstado(body.getEstado());
        servicioRepository.save(servicio);

        registrarAuditoria(auth, BitacoraAuditoria.AccionAuditoria.UPDATE,
                servicio.getIdServicio().toString(),
                "Estado de servicio actualizado a " + (body.getEstado() ? "ACTIVO" : "INACTIVO"), httpReq);

        return ResponseEntity.ok(servicio);
    }

    private void registrarAuditoria(Authentication auth, BitacoraAuditoria.AccionAuditoria accion,
                                    String idRegistro, String detalle, HttpServletRequest httpReq) {
        Usuario u = usuarioRepository.findByCorreoAndEstadoTrue(auth.getName()).orElse(null);
        auditoriaService.registrar(u, accion, "servicio", idRegistro, detalle, httpReq);
    }

    @Data
    public static class EstadoRequest {
        private Boolean estado;
    }
}
