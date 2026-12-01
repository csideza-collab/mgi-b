package com.api.mgi_b.dto;

import lombok.*;

@Data
@AllArgsConstructor
@Builder
public class LoginResponse {
    private String token;
    private Long idUsuario;
    private String nombreCompleto;
    private String correo;
    private String rol;
    private Boolean requiereCambioPassword;
}
