package com.api.mgi_b.service;

import com.api.mgi_b.entity.*;
import com.api.mgi_b.repository.BitacoraAuditoriaRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuditoriaService {

    private final BitacoraAuditoriaRepository bitacoraRepository;

    public void registrar(
            Usuario usuario,
            BitacoraAuditoria.AccionAuditoria accion,
            String entidad,
            String idRegistro,
            String detalle,
            HttpServletRequest request) {

        String ip = request != null ? request.getRemoteAddr() : "SISTEMA";
        bitacoraRepository.save(BitacoraAuditoria.builder()
                .usuario(usuario)
                .accion(accion)
                .entidadAfectada(entidad)
                .idRegistroAfectado(idRegistro)
                .detalle(detalle)
                .ipOrigen(ip)
                .build());
    }
}
