package br.com.nexo.system;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ModoConexaoTest {
    @Test void argumentoExplicitoPreservaModoTerminal() {
        assertTrue(SystemApplication.conexaoExterna(List.of("--spring.datasource.url=jdbc:postgresql://localhost/db")));
    }

    @Test void argumentoConfigurarForcaAssistente() {
        assertFalse(SystemApplication.conexaoExterna(List.of("--spring.datasource.url=jdbc:postgresql://localhost/db", "--configurar-banco")));
    }
}
