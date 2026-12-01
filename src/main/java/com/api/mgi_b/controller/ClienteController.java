package com.api.mgi_b.controller;

import com.api.mgi_b.entity.BitacoraAuditoria;
import com.api.mgi_b.entity.Cliente;
import com.api.mgi_b.entity.Usuario;
import com.api.mgi_b.repository.ClienteRepository;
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
@RequestMapping("/api/clientes")
@RequiredArgsConstructor
public class ClienteController {

    private final ClienteRepository clienteRepository;
    private final UsuarioRepository usuarioRepository;
    private final AuditoriaService auditoriaService;

    @GetMapping
    public List<Cliente> listar(@RequestParam(required = false) String buscar) {
        if (buscar != null && !buscar.isBlank()) {
            return clienteRepository.findByRazonSocialNombreContainingIgnoreCaseAndEstadoTrue(buscar);
        }
        return clienteRepository.findAll();
    }

    @GetMapping("/{id}")
    public ResponseEntity<Cliente> obtenerPorId(@PathVariable Long id) {
        Cliente cliente = clienteRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Cliente no encontrado"));
        return ResponseEntity.ok(cliente);
    }

    @GetMapping("/documento/{numeroDocumento}")
    public ResponseEntity<Cliente> buscarPorDocumento(@PathVariable String numeroDocumento) {
        Cliente cliente = clienteRepository.findByNumeroDocumento(numeroDocumento)
                .orElseThrow(() -> new RuntimeException("No existe cliente con documento " + numeroDocumento));
        return ResponseEntity.ok(cliente);
    }

    @PostMapping
    public ResponseEntity<Cliente> registrar(
            @RequestBody Cliente req,
            Authentication auth,
            HttpServletRequest httpReq) {

        if (clienteRepository.existsByNumeroDocumento(req.getNumeroDocumento())) {
            throw new RuntimeException("Ya existe un cliente con el documento " + req.getNumeroDocumento());
        }

        req.setIdCliente(null);
        req.setEstado(true);
        Cliente guardado = clienteRepository.save(req);

        registrarAuditoria(auth, BitacoraAuditoria.AccionAuditoria.INSERT,
                guardado.getIdCliente().toString(),
                "Registro de cliente " + guardado.getRazonSocialNombre(), httpReq);

        return ResponseEntity.status(HttpStatus.CREATED).body(guardado);
    }

    @PutMapping("/{id}")
    public ResponseEntity<Cliente> actualizar(
            @PathVariable Long id,
            @RequestBody Cliente req,
            Authentication auth,
            HttpServletRequest httpReq) {

        Cliente existente = clienteRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Cliente no encontrado"));

        if (!existente.getNumeroDocumento().equals(req.getNumeroDocumento())
                && clienteRepository.existsByNumeroDocumento(req.getNumeroDocumento())) {
            throw new RuntimeException("El número de documento ya pertenece a otro cliente");
        }

        existente.setTipoPersona(req.getTipoPersona());
        existente.setTipoDocumento(req.getTipoDocumento());
        existente.setNumeroDocumento(req.getNumeroDocumento());
        existente.setRazonSocialNombre(req.getRazonSocialNombre());
        existente.setDireccion(req.getDireccion());
        existente.setTelefono(req.getTelefono());
        existente.setCorreo(req.getCorreo());
        existente.setPersonaContacto(req.getPersonaContacto());

        Cliente actualizado = clienteRepository.save(existente);

        registrarAuditoria(auth, BitacoraAuditoria.AccionAuditoria.UPDATE,
                actualizado.getIdCliente().toString(),
                "Actualización de cliente " + actualizado.getRazonSocialNombre(), httpReq);

        return ResponseEntity.ok(actualizado);
    }

    @PutMapping("/{id}/estado")
    public ResponseEntity<Cliente> cambiarEstado(
            @PathVariable Long id,
            @RequestBody EstadoRequest body,
            Authentication auth,
            HttpServletRequest httpReq) {

        Cliente cliente = clienteRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Cliente no encontrado"));
        cliente.setEstado(body.getEstado());
        clienteRepository.save(cliente);

        registrarAuditoria(auth, BitacoraAuditoria.AccionAuditoria.UPDATE,
                cliente.getIdCliente().toString(),
                "Cambio de estado de cliente a " + (body.getEstado() ? "ACTIVO" : "INACTIVO"), httpReq);

        return ResponseEntity.ok(cliente);
    }

    private void registrarAuditoria(Authentication auth, BitacoraAuditoria.AccionAuditoria accion,
                                    String idRegistro, String detalle, HttpServletRequest httpReq) {
        Usuario u = usuarioRepository.findByCorreoAndEstadoTrue(auth.getName()).orElse(null);
        auditoriaService.registrar(u, accion, "cliente", idRegistro, detalle, httpReq);
    }

    @Data
    public static class EstadoRequest {
        private Boolean estado;
    }
}
