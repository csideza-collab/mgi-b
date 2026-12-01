package com.api.mgi_b.config;

import com.api.mgi_b.entity.*;
import com.api.mgi_b.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

    private final RolRepository rolRepository;
    private final EmpleadoRepository empleadoRepository;
    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    public void run(String... args) {
        if (usuarioRepository.count() == 0) {
            Rol rolAdmin = rolRepository.findByNombre("Administrador")
                    .orElseThrow(() -> new RuntimeException("No se encontró el rol 'Administrador' en bd_mgi"));

            Empleado adminEmp = empleadoRepository.save(Empleado.builder()
                    .nombres("Jhon Fredy")
                    .apellidos("Arias")
                    .dni("40000001")
                    .cargo("Administrador General")
                    .correoCorporativo("admin@mgi.com.pe")
                    .estado(true)
                    .build());

            usuarioRepository.save(Usuario.builder()
                    .empleado(adminEmp)
                    .rol(rolAdmin)
                    .correo("admin@mgi.com.pe")
                    .passwordHash(passwordEncoder.encode("Admin2026*"))
                    .requiereCambioPassword(false)
                    .estado(true)
                    .build());
        }
    }
}
