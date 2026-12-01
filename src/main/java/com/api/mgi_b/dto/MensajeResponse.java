package com.api.mgi_b.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class MensajeResponse {
    private String mensaje;
    private String dato;

    public MensajeResponse(String mensaje) {
        this.mensaje = mensaje;
    }
}
