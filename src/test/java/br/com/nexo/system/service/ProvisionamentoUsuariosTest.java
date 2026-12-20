package br.com.nexo.system.service;

import br.com.nexo.system.domain.Usuario;
import br.com.nexo.system.repository.UsuarioRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProvisionamentoUsuariosTest {
    @Test
    void protegeContaLegadaEPermiteProvisionarSemSobrescreverSenhaExistente() {
        var repo = mock(UsuarioRepository.class);
        var encoder = new BCryptPasswordEncoder(4);
        var admin = new Usuario();
        admin.setLogin("admin");
        admin.setPerfil("ADMIN");
        admin.exigirRedefinicao();
        when(repo.findByLoginIgnoreCase("admin")).thenReturn(Optional.of(admin));
        when(repo.findByLoginIgnoreCase("caixa")).thenReturn(Optional.empty());

        new ProvisionamentoUsuarios(repo, encoder, "", "").run(null);
        assertFalse(admin.getAtivo());
        assertTrue(admin.isRedefinicaoPendente());

        var senha = "nova-senha-exclusiva";
        new ProvisionamentoUsuarios(repo, encoder, senha, "").run(null);
        assertTrue(admin.getAtivo());
        assertFalse(admin.isRedefinicaoPendente());
        assertTrue(encoder.matches(senha, admin.getSenha()));

        String hash = admin.getSenha();
        new ProvisionamentoUsuarios(repo, encoder, "outra-senha-exclusiva", "").run(null);
        assertEquals(hash, admin.getSenha());
    }

    @Test
    void invalidaSenhaDemonstracaoMesmoSeJaFoiConvertidaParaBcrypt() {
        var repo = mock(UsuarioRepository.class);
        var encoder = new BCryptPasswordEncoder(4);
        var admin = new Usuario();
        admin.setLogin("admin");
        admin.definirSenha("1234", encoder);
        when(repo.findByLoginIgnoreCase("admin")).thenReturn(Optional.of(admin));
        when(repo.findByLoginIgnoreCase("caixa")).thenReturn(Optional.empty());
        new ProvisionamentoUsuarios(repo, encoder, "", "").run(null);
        assertFalse(admin.getAtivo());
        assertTrue(admin.isRedefinicaoPendente());
        assertFalse(admin.getSenha().startsWith("$2"));
    }
}
