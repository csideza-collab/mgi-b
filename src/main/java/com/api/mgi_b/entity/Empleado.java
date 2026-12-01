package com.api.mgi_b.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "empleado")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Empleado {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_empleado")
    private Long idEmpleado;

    @Column(nullable = false, length = 100)
    private String nombres;

    @Column(nullable = false, length = 100)
    private String apellidos;

    @Column(nullable = false, unique = true, columnDefinition = "CHAR(8)")
    private String dni;

    @Column(nullable = false, length = 80)
    private String cargo;

    @Column(length = 20)
    private String telefono;

    @Column(name = "correo_corporativo", unique = true, length = 120)
    private String correoCorporativo;

    @Builder.Default
    @Column(nullable = false)
    private Boolean estado = true;

    @Column(name = "fecha_creacion", insertable = false, updatable = false)
    private LocalDateTime fechaCreacion;
}
