package br.com.nexo.system.config;

import com.sun.jna.platform.win32.Crypt32Util;
import com.sun.jna.platform.win32.WinCrypt;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.Locale;

/** DPAPI no escopo do usuário Windows atual (não no escopo da máquina). */
final class CofreDpapi implements ConfiguracaoLocal.Cofre {
    @Override public boolean disponivel() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
    }

    private byte[] contexto(DadosConexaoLocal dados) {
        return ("NexoPDV:" + dados.url() + ":" + dados.usuario()).getBytes(StandardCharsets.UTF_8);
    }

    @Override public String proteger(String segredo, DadosConexaoLocal dados) throws IOException {
        if (!disponivel()) throw new IOException("DPAPI somente no Windows.");
        byte[] claro = segredo.getBytes(StandardCharsets.UTF_8);
        try {
            return Base64.getEncoder().encodeToString(Crypt32Util.cryptProtectData(claro, contexto(dados),
                    WinCrypt.CRYPTPROTECT_UI_FORBIDDEN, "Nexo PDV", null));
        } catch (RuntimeException | LinkageError erro) {
            throw new IOException("O Windows não conseguiu proteger a senha.");
        } finally {
            Arrays.fill(claro, (byte) 0);
        }
    }

    @Override public String recuperar(String protegido, DadosConexaoLocal dados) throws IOException {
        if (!disponivel()) throw new IOException("DPAPI somente no Windows.");
        byte[] claro = null;
        try {
            claro = Crypt32Util.cryptUnprotectData(Base64.getDecoder().decode(protegido), contexto(dados),
                    WinCrypt.CRYPTPROTECT_UI_FORBIDDEN, null);
            return new String(claro, StandardCharsets.UTF_8);
        } catch (RuntimeException | LinkageError erro) {
            throw new IOException("A senha salva não pôde ser recuperada. Informe-a novamente.");
        } finally {
            if (claro != null) Arrays.fill(claro, (byte) 0);
        }
    }
}
