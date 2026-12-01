package com.api.mgi_b.dto;

import jakarta.validation.constraints.*;
import lombok.Data;

@Data
public class CrearUsuarioRequest {
    @NotBlank
    private String nombres;

    @NotBlank
    private String apellidos;

    @NotBlank
    @Size(min = 8, max = 8, message = "El DNI debe tener 8 dígitos")
    private String dni;

    @NotBlank
    private String cargo;

    private String telefono;

    @NotBlank
    @Email
    private String correo;

    @NotBlank
    @Size(min = 6, message = "La contraseña debe tener al menos 6 caracteres")
    private String password;

    @NotNull
    private Long idRol;
}
