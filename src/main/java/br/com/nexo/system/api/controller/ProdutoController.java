package br.com.nexo.system.api.controller;

import br.com.nexo.system.api.dto.ProdutoRequest;
import br.com.nexo.system.api.dto.ProdutoResponse;
import br.com.nexo.system.api.dto.ProdutoStatusRequest;
import br.com.nexo.system.api.dto.ReporEstoqueRequest;
import br.com.nexo.system.domain.Produto;
import br.com.nexo.system.repository.ProdutoRepository;
import br.com.nexo.system.service.ProdutoService;
import jakarta.validation.Valid;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Escritas administrativas de catálogo no modo web; a consulta permanece no controlador versionado. */
@RestController
@Profile("web")
@RequestMapping("/api/v1/produtos")
public class ProdutoController {
    private final ProdutoService produtoService;
    private final ProdutoRepository produtoRepository;

    public ProdutoController(ProdutoService produtoService, ProdutoRepository produtoRepository) {
        this.produtoService = produtoService;
        this.produtoRepository = produtoRepository;
    }

    @PostMapping
    public ResponseEntity<ProdutoResponse> criar(@Valid @RequestBody ProdutoRequest request) {
        Produto salvo = produtoService.salvarOuAtualizar(toEntity(request));
        return ResponseEntity.status(HttpStatus.CREATED).body(ProdutoResponse.fromEntity(salvo));
    }

    @PutMapping("/{id}")
    public ProdutoResponse atualizar(@PathVariable Long id, @Valid @RequestBody ProdutoRequest request) {
        Produto existente = produtoRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        existente.setCodigoBarras(request.codigoBarras());
        existente.setDescricao(request.descricao());
        existente.setPrecoVenda(request.precoVenda());
        existente.setEstoqueAtual(request.estoqueAtual());
        return ProdutoResponse.fromEntity(produtoService.salvarOuAtualizar(existente));
    }

    @PatchMapping("/{id}/estoque")
    public ProdutoResponse reporEstoque(@PathVariable Long id, @Valid @RequestBody ReporEstoqueRequest request) {
        return ProdutoResponse.fromEntity(produtoService.reporEstoque(id, request.quantidade()));
    }

    @PatchMapping("/{id}/status")
    public ProdutoResponse alterarStatus(@PathVariable Long id, @Valid @RequestBody ProdutoStatusRequest request) {
        return ProdutoResponse.fromEntity(produtoService.alterarStatus(id, request.ativo()));
    }

    private static Produto toEntity(ProdutoRequest request) {
        Produto produto = new Produto();
        produto.setCodigoBarras(request.codigoBarras());
        produto.setDescricao(request.descricao());
        produto.setPrecoVenda(request.precoVenda());
        produto.setEstoqueAtual(request.estoqueAtual());
        return produto;
    }

}
