package br.com.nexo.system.web;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
@Profile("web")
public class WebApiExceptionHandler {
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ApiErrorResponse> status(ResponseStatusException exception) {
        int status = exception.getStatusCode().value();
        String error = HttpStatus.resolve(status) == null ? "Erro" : HttpStatus.valueOf(status).getReasonPhrase();
        String message = exception.getReason() == null || exception.getReason().isBlank()
                ? error : exception.getReason();
        return response(status, error, message, Map.of());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> validacao(MethodArgumentNotValidException exception) {
        Map<String, String> fields = new LinkedHashMap<>();
        exception.getBindingResult().getFieldErrors().forEach(erro ->
                fields.putIfAbsent(erro.getField(), erro.getDefaultMessage()));
        return response(400, "Bad Request", "Um ou mais campos são inválidos.", fields);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> corpoInvalido(HttpMessageNotReadableException exception) {
        return response(400, "Bad Request", "Corpo da requisição inválido.", Map.of());
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiErrorResponse> parametroInvalido(MethodArgumentTypeMismatchException exception) {
        return response(400, "Bad Request", "Um ou mais parâmetros são inválidos.",
                Map.of(exception.getName(), "Informe um valor válido."));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiErrorResponse> parametroObrigatorioAusente(MissingServletRequestParameterException exception) {
        return response(400, "Bad Request", "Informe os parâmetros obrigatórios.",
                Map.of(exception.getParameterName(), "Este parâmetro é obrigatório."));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiErrorResponse> entradaInvalida(IllegalArgumentException exception) {
        return response(400, "Bad Request", mensagem(exception, "Entrada inválida."), Map.of());
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<ApiErrorResponse> conflito(IllegalStateException exception) {
        return response(409, "Conflict", mensagem(exception, "Conflito de estado."), Map.of());
    }

    private static ResponseEntity<ApiErrorResponse> response(int status, String error, String message,
                                                             Map<String, String> fields) {
        return ResponseEntity.status(status)
                .body(new ApiErrorResponse(java.time.Instant.now().toString(), status, error, message, fields));
    }

    private static String mensagem(Exception exception, String padrao) {
        return exception.getMessage() == null || exception.getMessage().isBlank() ? padrao : exception.getMessage();
    }
}
