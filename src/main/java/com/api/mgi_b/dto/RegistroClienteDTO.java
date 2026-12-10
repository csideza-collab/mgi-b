package com.api.mgi_b.dto;

import lombok.Data;

@Data
public class RegistroClienteDTO {
    private String tipoDocumento;
    private String numeroDocumento;
    private String nombreRazonSocial;
    private String correo;
    private String telefono;
    private String direccion;
    private String password;
    private String codigoVerificacion;
}
