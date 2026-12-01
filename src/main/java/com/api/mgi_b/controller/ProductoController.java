package com.api.mgi_b.controller;

import com.api.mgi_b.entity.BitacoraAuditoria;
import com.api.mgi_b.entity.MovimientoInventario;
import com.api.mgi_b.entity.Producto;
import com.api.mgi_b.entity.Usuario;
import com.api.mgi_b.repository.MovimientoInventarioRepository;
import com.api.mgi_b.repository.ProductoRepository;
import com.api.mgi_b.repository.UsuarioRepository;
import com.api.mgi_b.service.AuditoriaService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/productos")
@RequiredArgsConstructor
public class ProductoController {

    private final ProductoRepository productoRepository;
    private final MovimientoInventarioRepository movimientoRepository;
    private final UsuarioRepository usuarioRepository;
    private final AuditoriaService auditoriaService;

    @GetMapping
    public List<Producto> listar(@RequestParam(defaultValue = "false") boolean soloActivos) {
        return soloActivos ? productoRepository.findByEstadoTrue() : productoRepository.findAll();
    }

    @GetMapping("/bajo-stock")
    public List<Producto> listarBajoStock() {
        return productoRepository.findProductosBajoStock();
    }

    @GetMapping("/{id}")
    public ResponseEntity<Producto> obtenerPorId(@PathVariable Long id) {
        Producto producto = productoRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Producto no encontrado"));
        return ResponseEntity.ok(producto);
    }

    @PostMapping
    @Transactional
    public ResponseEntity<Producto> crear(
            @RequestBody Producto req,
            Authentication auth,
            HttpServletRequest httpReq) {

        req.setIdProducto(null);
        req.setEstado(true);
        if (req.getStockActual() == null) {
            req.setStockActual(0);
        }
        Producto guardado = productoRepository.save(req);

        Usuario u = usuarioRepository.findByCorreoAndEstadoTrue(auth.getName())
                .orElseThrow(() -> new RuntimeException("Usuario no autenticado"));

        if (guardado.getStockActual() > 0) {
            movimientoRepository.save(MovimientoInventario.builder()
                    .producto(guardado)
                    .usuario(u)
                    .tipoMovimiento(MovimientoInventario.TipoMovimiento.INGRESO_COMPRA)
                    .cantidad(guardado.getStockActual())
                    .stockAnterior(0)
                    .stockNuevo(guardado.getStockActual())
                    .referenciaDocumento("INV-INICIAL")
                    .observacion("Stock inicial al registrar producto")
                    .build());
        }

        auditoriaService.registrar(u, BitacoraAuditoria.AccionAuditoria.INSERT,
                "producto", guardado.getIdProducto().toString(),
                "Creación de producto " + guardado.getCodigo() + " - " + guardado.getNombre(), httpReq);

        return ResponseEntity.status(HttpStatus.CREATED).body(guardado);
    }

    @PutMapping("/{id}")
    public ResponseEntity<Producto> actualizar(
            @PathVariable Long id,
            @RequestBody Producto req,
            Authentication auth,
            HttpServletRequest httpReq) {

        Producto existente = productoRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Producto no encontrado"));

        existente.setCodigo(req.getCodigo());
        existente.setNombre(req.getNombre());
        existente.setDescripcion(req.getDescripcion());
        existente.setUnidadMedida(req.getUnidadMedida());
        existente.setCostoCompra(req.getCostoCompra());
        existente.setPrecioVenta(req.getPrecioVenta());
        existente.setStockMinimo(req.getStockMinimo());

        Producto actualizado = productoRepository.save(existente);

        Usuario u = usuarioRepository.findByCorreoAndEstadoTrue(auth.getName()).orElse(null);
        auditoriaService.registrar(u, BitacoraAuditoria.AccionAuditoria.UPDATE,
                "producto", actualizado.getIdProducto().toString(),
                "Actualización de producto " + actualizado.getCodigo(), httpReq);

        return ResponseEntity.ok(actualizado);
    }

    @PutMapping("/{id}/estado")
    public ResponseEntity<Producto> cambiarEstado(
            @PathVariable Long id,
            @RequestBody EstadoRequest body,
            Authentication auth,
            HttpServletRequest httpReq) {

        Producto producto = productoRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Producto no encontrado"));
        producto.setEstado(body.getEstado());
        productoRepository.save(producto);

        Usuario u = usuarioRepository.findByCorreoAndEstadoTrue(auth.getName()).orElse(null);
        auditoriaService.registrar(u, BitacoraAuditoria.AccionAuditoria.UPDATE,
                "producto", producto.getIdProducto().toString(),
                "Estado de producto actualizado a " + (body.getEstado() ? "ACTIVO" : "INACTIVO"), httpReq);

        return ResponseEntity.ok(producto);
    }

    @PostMapping("/{id}/movimiento")
    @Transactional
    public ResponseEntity<MovimientoInventario> registrarMovimiento(
            @PathVariable Long id,
            @RequestBody MovimientoRequest req,
            Authentication auth,
            HttpServletRequest httpReq) {

        Producto producto = productoRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Producto no encontrado"));

        Usuario u = usuarioRepository.findByCorreoAndEstadoTrue(auth.getName())
                .orElseThrow(() -> new RuntimeException("Usuario no autenticado"));

        int anterior = producto.getStockActual();
        int nuevo;

        if (req.getTipoMovimiento() == MovimientoInventario.TipoMovimiento.INGRESO_COMPRA) {
            if (req.getCantidad() <= 0) {
                throw new RuntimeException("La cantidad de ingreso debe ser mayor a 0");
            }
            nuevo = anterior + req.getCantidad();
        } else if (req.getTipoMovimiento() == MovimientoInventario.TipoMovimiento.AJUSTE_MANUAL) {
            nuevo = anterior + req.getCantidad();
            if (nuevo < 0) {
                throw new RuntimeException("El ajuste no puede dejar el stock en negativo");
            }
        } else {
            throw new RuntimeException("Tipo de movimiento no permitido manualmente");
        }

        producto.setStockActual(nuevo);
        productoRepository.save(producto);

        MovimientoInventario mov = movimientoRepository.save(MovimientoInventario.builder()
                .producto(producto)
                .usuario(u)
                .tipoMovimiento(req.getTipoMovimiento())
                .cantidad(req.getCantidad())
                .stockAnterior(anterior)
                .stockNuevo(nuevo)
                .referenciaDocumento(req.getReferenciaDocumento())
                .observacion(req.getObservacion())
                .build());

        auditoriaService.registrar(u, BitacoraAuditoria.AccionAuditoria.UPDATE,
                "producto", producto.getIdProducto().toString(),
                "Movimiento de stock (" + req.getTipoMovimiento() + "): " + anterior + " -> " + nuevo, httpReq);

        return ResponseEntity.status(HttpStatus.CREATED).body(mov);
    }

    @GetMapping("/{id}/movimientos")
    public List<MovimientoInventario> historialMovimientos(@PathVariable Long id) {
        return movimientoRepository.findByProductoIdProductoOrderByFechaMovimientoDesc(id);
    }

    @Data
    public static class EstadoRequest {
        private Boolean estado;
    }

    @Data
    public static class MovimientoRequest {
        private MovimientoInventario.TipoMovimiento tipoMovimiento;
        private Integer cantidad;
        private String referenciaDocumento;
        private String observacion;
    }
}
