package br.com.nexo.system.service;

import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import org.junit.jupiter.api.Test;

class BackupServiceTest {
    @Test
    void retencaoNaoApagaOutrosArquivosSql() {
        assertTrue(BackupService.arquivoGerenciado(Path.of("nexo_db_20261220_120000.sql")));
        assertTrue(BackupService.arquivoGerenciado(Path.of("nexo_db_20261220_120000_0123456789abcdef0123456789abcdef.sql")));
        assertFalse(BackupService.arquivoGerenciado(Path.of("backup-manual.sql")));
        assertFalse(BackupService.arquivoGerenciado(Path.of("nexo_db_importante.sql")));
    }
}
