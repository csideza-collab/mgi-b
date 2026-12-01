package com.api.mgi_b.security;

import com.api.mgi_b.entity.Usuario;
import com.api.mgi_b.repository.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.*;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.Collections;

@Service
@RequiredArgsConstructor
public class UserDetailsServiceImpl implements UserDetailsService {

    private final UsuarioRepository usuarioRepository;

    @Override
    public UserDetails loadUserByUsername(String correo) throws UsernameNotFoundException {
        Usuario usuario = usuarioRepository.findByCorreoAndEstadoTrue(correo)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado o inactivo: " + correo));

        String rolNormalizado = Normalizer.normalize(usuario.getRol().getNombre(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replace(" ", "_")
                .toUpperCase();

        return new User(
                usuario.getCorreo(),
                usuario.getPasswordHash(),
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_" + rolNormalizado))
        );
    }
}
