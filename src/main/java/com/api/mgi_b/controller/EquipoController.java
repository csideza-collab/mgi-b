package com.api.mgi_b.controller;

import com.api.mgi_b.entity.BitacoraAuditoria;
import com.api.mgi_b.entity.Equipo;
import com.api.mgi_b.entity.Usuario;
import com.api.mgi_b.repository.EquipoRepository;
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
@RequestMapping("/api/equipos")
@RequiredArgsConstructor
public class EquipoController {

    private final EquipoRepository equipoRepository;
    private final UsuarioRepository usuarioRepository;
    private final AuditoriaService auditoriaService;

    @GetMapping
    public List<Equipo> listar(@RequestParam(defaultValue = "false") boolean soloDisponibles) {
        if (soloDisponibles) {
            return equipoRepository.findByEstadoOperativoAndEstadoTrue(Equipo.EstadoOperativo.DISPONIBLE);
        }
        return equipoRepository.findAll();
    }

    @GetMapping("/{id}")
    public ResponseEntity<Equipo> obtenerPorId(@PathVariable Long id) {
        Equipo equipo = equipoRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Equipo no encontrado"));
        return ResponseEntity.ok(equipo);
    }

    @PostMapping
    public ResponseEntity<Equipo> crear(
            @RequestBody Equipo req,
            Authentication auth,
            HttpServletRequest httpReq) {

        req.setIdEquipo(null);
        req.setEstado(true);
        if (req.getEstadoOperativo() == null) {
            req.setEstadoOperativo(Equipo.EstadoOperativo.DISPONIBLE);
        }
        Equipo guardado = equipoRepository.save(req);

        registrarAuditoria(auth, BitacoraAuditoria.AccionAuditoria.INSERT,
                guardado.getIdEquipo().toString(),
                "Registro de equipo " + guardado.getCodigoInventario() + " - " + guardado.getNombre(), httpReq);

        return ResponseEntity.status(HttpStatus.CREATED).body(guardado);
    }

    @PutMapping("/{id}")
    public ResponseEntity<Equipo> actualizar(
            @PathVariable Long id,
            @RequestBody Equipo req,
            Authentication auth,
            HttpServletRequest httpReq) {

        Equipo existente = equipoRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Equipo no encontrado"));

        existente.setCodigoInventario(req.getCodigoInventario());
        existente.setNombre(req.getNombre());
        existente.setMarcaModelo(req.getMarcaModelo());
        existente.setNumeroSerie(req.getNumeroSerie());
        existente.setCostoOperativoBase(req.getCostoOperativoBase());
        existente.setTarifaAlquilerDia(req.getTarifaAlquilerDia());

        Equipo actualizado = equipoRepository.save(existente);

        registrarAuditoria(auth, BitacoraAuditoria.AccionAuditoria.UPDATE,
                actualizado.getIdEquipo().toString(),
                "Actualización de equipo " + actualizado.getCodigoInventario(), httpReq);

        return ResponseEntity.ok(actualizado);
    }

    @PutMapping("/{id}/estado-operativo")
    public ResponseEntity<Equipo> cambiarEstadoOperativo(
            @PathVariable Long id,
            @RequestBody EstadoOperativoRequest body,
            Authentication auth,
            HttpServletRequest httpReq) {

        Equipo equipo = equipoRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Equipo no encontrado"));

        if (equipo.getEstadoOperativo() == Equipo.EstadoOperativo.ALQUILADO
                && body.getEstadoOperativo() == Equipo.EstadoOperativo.DISPONIBLE) {
            throw new RuntimeException("El equipo tiene un alquiler activo; finalice la devolución desde el módulo de alquileres");
        }

        equipo.setEstadoOperativo(body.getEstadoOperativo());
        equipoRepository.save(equipo);

        registrarAuditoria(auth, BitacoraAuditoria.AccionAuditoria.UPDATE,
                equipo.getIdEquipo().toString(),
                "Estado operativo cambiado a " + body.getEstadoOperativo(), httpReq);

        return ResponseEntity.ok(equipo);
    }

    @PutMapping("/{id}/estado")
    public ResponseEntity<Equipo> cambiarEstado(
            @PathVariable Long id,
            @RequestBody EstadoRequest body,
            Authentication auth,
            HttpServletRequest httpReq) {

        Equipo equipo = equipoRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Equipo no encontrado"));
        equipo.setEstado(body.getEstado());
        equipoRepository.save(equipo);

        registrarAuditoria(auth, BitacoraAuditoria.AccionAuditoria.UPDATE,
                equipo.getIdEquipo().toString(),
                "Estado de equipo actualizado a " + (body.getEstado() ? "ACTIVO" : "INACTIVO"), httpReq);

        return ResponseEntity.ok(equipo);
    }

    private void registrarAuditoria(Authentication auth, BitacoraAuditoria.AccionAuditoria accion,
                                    String idRegistro, String detalle, HttpServletRequest httpReq) {
        Usuario u = usuarioRepository.findByCorreoAndEstadoTrue(auth.getName()).orElse(null);
        auditoriaService.registrar(u, accion, "equipo", idRegistro, detalle, httpReq);
    }

    @Data
    public static class EstadoOperativoRequest {
        private Equipo.EstadoOperativo estadoOperativo;
    }

    @Data
    public static class EstadoRequest {
        private Boolean estado;
    }
}
