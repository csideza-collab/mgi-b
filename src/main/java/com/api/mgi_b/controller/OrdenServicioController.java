package com.api.mgi_b.controller;

import com.api.mgi_b.entity.BitacoraAuditoria;
import com.api.mgi_b.entity.Cliente;
import com.api.mgi_b.entity.Cotizacion;
import com.api.mgi_b.entity.Empleado;
import com.api.mgi_b.entity.OrdenServicio;
import com.api.mgi_b.entity.SeguimientoOrdenServicio;
import com.api.mgi_b.entity.Servicio;
import com.api.mgi_b.entity.Usuario;
import com.api.mgi_b.repository.ClienteRepository;
import com.api.mgi_b.repository.CotizacionRepository;
import com.api.mgi_b.repository.EmpleadoRepository;
import com.api.mgi_b.repository.OrdenServicioRepository;
import com.api.mgi_b.repository.SeguimientoOrdenServicioRepository;
import com.api.mgi_b.repository.ServicioRepository;
import com.api.mgi_b.repository.UsuarioRepository;
import com.api.mgi_b.service.AuditoriaService;
import com.api.mgi_b.service.EmailService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.Builder;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/ordenes-servicio")
@RequiredArgsConstructor
public class OrdenServicioController {

    private final OrdenServicioRepository ordenServicioRepository;
    private final SeguimientoOrdenServicioRepository seguimientoRepository;
    private final CotizacionRepository cotizacionRepository;
    private final ClienteRepository clienteRepository;
    private final ServicioRepository servicioRepository;
    private final EmpleadoRepository empleadoRepository;
    private final UsuarioRepository usuarioRepository;
    private final AuditoriaService auditoriaService;
    private final EmailService emailService;

    @GetMapping
    public List<OrdenServicioResponse> listar() {
        return ordenServicioRepository.findAllByOrderByFechaProgramadaInicioDesc()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @GetMapping("/{id}")
    public ResponseEntity<OrdenServicioResponse> obtenerPorId(@PathVariable Long id) {
        OrdenServicio orden = ordenServicioRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Orden de servicio no encontrada"));
        return ResponseEntity.ok(toResponse(orden));
    }

    @GetMapping("/proximas-vencer")
    public List<OrdenServicioResponse> listarProximasVencer() {
        LocalDate hoy = LocalDate.now();
        List<OrdenServicio.EstadoEjecucion> estadosActivos = List.of(
                OrdenServicio.EstadoEjecucion.PROGRAMADA,
                OrdenServicio.EstadoEjecucion.EN_PROCESO
        );
        return ordenServicioRepository
                .findByEstadoEjecucionInAndFechaProgramadaFinBetween(estadosActivos, hoy, hoy.plusDays(3))
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @PostMapping
    @Transactional
    public ResponseEntity<OrdenServicioResponse> crear(
            @RequestBody OrdenServicioRequest req,
            Authentication auth,
            HttpServletRequest httpReq) {

        Cliente cliente = clienteRepository.findById(req.getIdCliente())
                .orElseThrow(() -> new RuntimeException("Cliente no encontrado"));

        Servicio servicio = servicioRepository.findById(req.getIdServicio())
                .orElseThrow(() -> new RuntimeException("Servicio no encontrado"));

        Empleado tecnico = empleadoRepository.findById(req.getIdTecnicoAsignado())
                .orElseThrow(() -> new RuntimeException("Técnico asignado no encontrado"));

        Cotizacion cotizacion = null;
        if (req.getIdCotizacion() != null) {
            cotizacion = cotizacionRepository.findById(req.getIdCotizacion())
                    .orElseThrow(() -> new RuntimeException("Cotización no encontrada"));
            if (cotizacion.getEstado() == Cotizacion.EstadoCotizacion.ENVIADA
                    || cotizacion.getEstado() == Cotizacion.EstadoCotizacion.BORRADOR) {
                cotizacion.setEstado(Cotizacion.EstadoCotizacion.ACEPTADA);
                cotizacionRepository.save(cotizacion);
            }
        }

        Usuario creador = usuarioRepository.findByCorreoAndEstadoTrue(auth.getName())
                .orElseThrow(() -> new RuntimeException("Usuario no autenticado"));

        long correlativo = ordenServicioRepository.count() + 1;
        String numeroOrden = String.format("OS-%04d", correlativo);

        BigDecimal costoEstimado = req.getCostoOperativoEstimado() != null
                ? req.getCostoOperativoEstimado()
                : servicio.getCostoBase();

        BigDecimal montoAcordado = req.getMontoAcordado() != null
                ? req.getMontoAcordado()
                : servicio.getTarifaComercial();

        OrdenServicio nueva = ordenServicioRepository.save(OrdenServicio.builder()
                .numeroOrden(numeroOrden)
                .cotizacion(cotizacion)
                .cliente(cliente)
                .servicio(servicio)
                .tecnicoAsignado(tecnico)
                .usuarioCreador(creador)
                .alcanceTecnico(req.getAlcanceTecnico())
                .fechaProgramadaInicio(req.getFechaProgramadaInicio())
                .fechaProgramadaFin(req.getFechaProgramadaFin())
                .costoOperativoEstimado(costoEstimado)
                .costoOperativoReal(BigDecimal.ZERO)
                .montoAcordado(montoAcordado)
                .estadoEjecucion(OrdenServicio.EstadoEjecucion.PROGRAMADA)
                .estadoConformidad(OrdenServicio.EstadoConformidad.PENDIENTE)
                .build());

        seguimientoRepository.save(SeguimientoOrdenServicio.builder()
                .ordenServicio(nueva)
                .usuario(creador)
                .estadoRegistrado(SeguimientoOrdenServicio.EstadoSeguimiento.PROGRAMADA)
                .porcentajeAvance(0)
                .informeTecnico("Orden de servicio programada y asignada a " + tecnico.getNombres() + " " + tecnico.getApellidos())
                .esSubsanacion(false)
                .build());

        auditoriaService.registrar(
                creador,
                BitacoraAuditoria.AccionAuditoria.INSERT,
                "orden_servicio",
                nueva.getIdOrdenServicio().toString(),
                "Generación de orden " + numeroOrden + " para cliente " + cliente.getRazonSocialNombre(),
                httpReq);

        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(nueva));
    }

    @GetMapping("/{id}/seguimientos")
    public List<SeguimientoResponse> listarSeguimientos(@PathVariable Long id) {
        return seguimientoRepository.findByOrdenServicioIdOrdenServicioOrderByFechaRegistroAsc(id)
                .stream()
                .map(this::toSeguimientoResponse)
                .toList();
    }

    @PostMapping("/{id}/seguimiento")
    @Transactional
    public ResponseEntity<SeguimientoResponse> registrarSeguimiento(
            @PathVariable Long id,
            @RequestBody SeguimientoRequest req,
            Authentication auth,
            HttpServletRequest httpReq) {

        OrdenServicio orden = ordenServicioRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Orden de servicio no encontrada"));

        if (orden.getEstadoEjecucion() == OrdenServicio.EstadoEjecucion.CANCELADA) {
            throw new RuntimeException("No se puede registrar seguimiento en una orden cancelada");
        }

        Usuario usuario = usuarioRepository.findByCorreoAndEstadoTrue(auth.getName())
                .orElseThrow(() -> new RuntimeException("Usuario no autenticado"));

        int avance = req.getPorcentajeAvance() != null ? req.getPorcentajeAvance() : 0;
        if (avance < 0 || avance > 100) {
            throw new RuntimeException("El porcentaje de avance debe estar entre 0 y 100");
        }

        SeguimientoOrdenServicio.EstadoSeguimiento estadoSeg = req.getEstadoRegistrado();
        if (estadoSeg == SeguimientoOrdenServicio.EstadoSeguimiento.EN_PROCESO
                || estadoSeg == SeguimientoOrdenServicio.EstadoSeguimiento.SUBSANACION) {
            if (orden.getFechaRealInicio() == null) {
                orden.setFechaRealInicio(LocalDateTime.now());
            }
            orden.setEstadoEjecucion(OrdenServicio.EstadoEjecucion.EN_PROCESO);
        } else if (estadoSeg == SeguimientoOrdenServicio.EstadoSeguimiento.TERMINADA) {
            if (orden.getFechaRealInicio() == null) {
                orden.setFechaRealInicio(LocalDateTime.now());
            }
            orden.setFechaRealFin(LocalDateTime.now());
            orden.setEstadoEjecucion(OrdenServicio.EstadoEjecucion.TERMINADA);
            avance = 100;
        } else if (estadoSeg == SeguimientoOrdenServicio.EstadoSeguimiento.OBSERVADA) {
            orden.setEstadoEjecucion(OrdenServicio.EstadoEjecucion.OBSERVADA);
        }

        if (req.getCostoOperativoReal() != null) {
            orden.setCostoOperativoReal(req.getCostoOperativoReal());
        }

        ordenServicioRepository.save(orden);

        if (estadoSeg == SeguimientoOrdenServicio.EstadoSeguimiento.TERMINADA
                && orden.getCliente().getCorreo() != null
                && !orden.getCliente().getCorreo().isBlank()) {
            try {
                emailService.enviarNotificacionFinServicio(
                        orden.getCliente().getCorreo(),
                        orden.getCliente().getRazonSocialNombre(),
                        orden.getNumeroOrden(),
                        orden.getServicio().getNombre()
                );
            } catch (Exception ignored) {
                // No revertir el cierre de la orden si falla el envío externo
            }
        }

        SeguimientoOrdenServicio seg = seguimientoRepository.save(SeguimientoOrdenServicio.builder()
                .ordenServicio(orden)
                .usuario(usuario)
                .estadoRegistrado(estadoSeg)
                .porcentajeAvance(avance)
                .informeTecnico(req.getInformeTecnico())
                .observacionCliente(req.getObservacionCliente())
                .esSubsanacion(Boolean.TRUE.equals(req.getEsSubsanacion())
                        || estadoSeg == SeguimientoOrdenServicio.EstadoSeguimiento.SUBSANACION)
                .build());

        auditoriaService.registrar(
                usuario,
                BitacoraAuditoria.AccionAuditoria.UPDATE,
                "orden_servicio",
                orden.getIdOrdenServicio().toString(),
                "Seguimiento registrado en " + orden.getNumeroOrden() + ": " + estadoSeg + " (" + avance + "%)",
                httpReq);

        return ResponseEntity.status(HttpStatus.CREATED).body(toSeguimientoResponse(seg));
    }

    @PutMapping("/{id}/conformidad")
    @Transactional
    public ResponseEntity<OrdenServicioResponse> registrarConformidad(
            @PathVariable Long id,
            @RequestBody ConformidadRequest req,
            Authentication auth,
            HttpServletRequest httpReq) {

        OrdenServicio orden = ordenServicioRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Orden de servicio no encontrada"));

        orden.setEstadoConformidad(req.getEstadoConformidad());
        orden.setObservacionesConformidad(req.getObservacionesConformidad());
        orden.setFechaConformidad(LocalDateTime.now());

        if (req.getEstadoConformidad() == OrdenServicio.EstadoConformidad.CON_RECLAMO) {
            orden.setEstadoEjecucion(OrdenServicio.EstadoEjecucion.OBSERVADA);
        } else if (req.getEstadoConformidad() == OrdenServicio.EstadoConformidad.CONFORME) {
            orden.setEstadoEjecucion(OrdenServicio.EstadoEjecucion.TERMINADA);
            if (orden.getFechaRealFin() == null) {
                orden.setFechaRealFin(LocalDateTime.now());
            }
        }

        ordenServicioRepository.save(orden);

        Usuario usuario = usuarioRepository.findByCorreoAndEstadoTrue(auth.getName()).orElse(null);
        auditoriaService.registrar(
                usuario,
                BitacoraAuditoria.AccionAuditoria.UPDATE,
                "orden_servicio",
                orden.getIdOrdenServicio().toString(),
                "Conformidad de " + orden.getNumeroOrden() + " registrada como " + req.getEstadoConformidad(),
                httpReq);

        return ResponseEntity.ok(toResponse(orden));
    }

    @GetMapping("/mis-ordenes")
    public List<OrdenServicioResponse> listarMisOrdenes(Authentication auth) {
        Cliente cliente = clienteRepository.findByCorreo(auth.getName())
                .orElseThrow(() -> new RuntimeException("Perfil de cliente no encontrado"));

        return ordenServicioRepository.findByClienteOrderByFechaProgramadaInicioDesc(cliente)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    private OrdenServicioResponse toResponse(OrdenServicio o) {
        String tecnicoNombre = o.getTecnicoAsignado() != null
                ? o.getTecnicoAsignado().getNombres() + " " + o.getTecnicoAsignado().getApellidos()
                : "";

        return OrdenServicioResponse.builder()
                .idOrdenServicio(o.getIdOrdenServicio())
                .numeroOrden(o.getNumeroOrden())
                .idCotizacion(o.getCotizacion() != null ? o.getCotizacion().getIdCotizacion() : null)
                .numeroCotizacion(o.getCotizacion() != null ? o.getCotizacion().getNumeroCotizacion() : null)
                .idCliente(o.getCliente().getIdCliente())
                .clienteNombre(o.getCliente().getRazonSocialNombre())
                .clienteDocumento(o.getCliente().getNumeroDocumento())
                .idServicio(o.getServicio().getIdServicio())
                .servicioNombre(o.getServicio().getNombre())
                .idTecnicoAsignado(o.getTecnicoAsignado().getIdEmpleado())
                .tecnicoNombre(tecnicoNombre)
                .alcanceTecnico(o.getAlcanceTecnico())
                .fechaProgramadaInicio(o.getFechaProgramadaInicio())
                .fechaProgramadaFin(o.getFechaProgramadaFin())
                .fechaRealInicio(o.getFechaRealInicio())
                .fechaRealFin(o.getFechaRealFin())
                .costoOperativoEstimado(o.getCostoOperativoEstimado())
                .costoOperativoReal(o.getCostoOperativoReal())
                .montoAcordado(o.getMontoAcordado())
                .estadoEjecucion(o.getEstadoEjecucion())
                .estadoConformidad(o.getEstadoConformidad())
                .observacionesConformidad(o.getObservacionesConformidad())
                .fechaConformidad(o.getFechaConformidad())
                .build();
    }

    private SeguimientoResponse toSeguimientoResponse(SeguimientoOrdenServicio s) {
        String registradoPor = s.getUsuario() != null && s.getUsuario().getEmpleado() != null
                ? s.getUsuario().getEmpleado().getNombres() + " " + s.getUsuario().getEmpleado().getApellidos()
                : "";

        return SeguimientoResponse.builder()
                .idSeguimiento(s.getIdSeguimiento())
                .idOrdenServicio(s.getOrdenServicio().getIdOrdenServicio())
                .estadoRegistrado(s.getEstadoRegistrado())
                .porcentajeAvance(s.getPorcentajeAvance())
                .informeTecnico(s.getInformeTecnico())
                .observacionCliente(s.getObservacionCliente())
                .esSubsanacion(s.getEsSubsanacion())
                .registradoPor(registradoPor)
                .fechaRegistro(s.getFechaRegistro())
                .build();
    }

    @Data
    public static class OrdenServicioRequest {
        private Long idCotizacion;
        private Long idCliente;
        private Long idServicio;
        private Long idTecnicoAsignado;
        private String alcanceTecnico;
        private LocalDate fechaProgramadaInicio;
        private LocalDate fechaProgramadaFin;
        private BigDecimal costoOperativoEstimado;
        private BigDecimal montoAcordado;
    }

    @Data
    public static class SeguimientoRequest {
        private SeguimientoOrdenServicio.EstadoSeguimiento estadoRegistrado;
        private Integer porcentajeAvance;
        private String informeTecnico;
        private String observacionCliente;
        private Boolean esSubsanacion;
        private BigDecimal costoOperativoReal;
    }

    @Data
    public static class ConformidadRequest {
        private OrdenServicio.EstadoConformidad estadoConformidad;
        private String observacionesConformidad;
    }

    @Data
    @Builder
    public static class OrdenServicioResponse {
        private Long idOrdenServicio;
        private String numeroOrden;
        private Long idCotizacion;
        private String numeroCotizacion;
        private Long idCliente;
        private String clienteNombre;
        private String clienteDocumento;
        private Long idServicio;
        private String servicioNombre;
        private Long idTecnicoAsignado;
        private String tecnicoNombre;
        private String alcanceTecnico;
        private LocalDate fechaProgramadaInicio;
        private LocalDate fechaProgramadaFin;
        private LocalDateTime fechaRealInicio;
        private LocalDateTime fechaRealFin;
        private BigDecimal costoOperativoEstimado;
        private BigDecimal costoOperativoReal;
        private BigDecimal montoAcordado;
        private OrdenServicio.EstadoEjecucion estadoEjecucion;
        private OrdenServicio.EstadoConformidad estadoConformidad;
        private String observacionesConformidad;
        private LocalDateTime fechaConformidad;
    }

    @Data
    @Builder
    public static class SeguimientoResponse {
        private Long idSeguimiento;
        private Long idOrdenServicio;
        private SeguimientoOrdenServicio.EstadoSeguimiento estadoRegistrado;
        private Integer porcentajeAvance;
        private String informeTecnico;
        private String observacionCliente;
        private Boolean esSubsanacion;
        private String registradoPor;
        private LocalDateTime fechaRegistro;
    }
}
