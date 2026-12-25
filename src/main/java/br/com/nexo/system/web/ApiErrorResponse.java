package br.com.nexo.system.web;

import tools.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.util.Map;

/** Formato comum de erro para respostas da API web, inclusive falhas dos filtros de segurança. */
public record ApiErrorResponse(String timestamp, int status, String error, String message,
                               Map<String, String> fields) {
    private static final ObjectMapper JSON = new ObjectMapper();

    public ApiErrorResponse {
        fields = fields == null ? Map.of() : Map.copyOf(fields);
    }

    public static ApiErrorResponse of(int status, String error, String message) {
        return new ApiErrorResponse(Instant.now().toString(), status, error, message, Map.of());
    }

    public static void write(HttpServletResponse response, int status, String error, String message)
            throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        JSON.writeValue(response.getOutputStream(), of(status, error, message));
    }
}
