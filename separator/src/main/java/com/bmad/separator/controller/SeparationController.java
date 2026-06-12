package com.bmad.separator.controller;

import com.bmad.separator.controller.dto.SeparationMessage;
import com.bmad.separator.controller.dto.SeparationRequest;
import com.bmad.separator.controller.dto.SeparationStatusResponse;
import com.bmad.separator.controller.dto.SeparationTotalizerResponse;
import com.bmad.separator.domain.enums.ProcessingStatus;
import com.bmad.separator.domain.service.SeparationCleanupService;
import com.bmad.separator.domain.service.SeparationTotalizerQueryService;
import com.bmad.separator.domain.service.SqsPublisherService;
import com.bmad.separator.domain.service.StatusService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/separation")
@Tag(name = "Separation", description = "Disparo de separação de XMLs fiscais por prefixo")
@RequiredArgsConstructor
public class SeparationController {
    private static final String MSG_NOT_FOUND = "Não foi possivel encontrar registros na base de dados";
    private static final String MSG_RUNNING = "Processo de separação em andamento";

    private final StatusService statusService;
    private final SqsPublisherService sqsPublisherService;
    private final SeparationTotalizerQueryService totalizerQueryService;
    private final SeparationCleanupService separationCleanupService;

    @PostMapping
    @Operation(summary = "Inicia o processo de separação", description = "Publica a mensagem no SQS para execução assíncrona.")
    @ApiResponses({
            @ApiResponse(responseCode = "202", description = "Processo iniciado"),
            @ApiResponse(responseCode = "400", description = "Payload inválido", content = @Content(schema = @Schema(implementation = Map.class)))
    })
    public ResponseEntity<Map<String, String>> separate(@Valid @RequestBody SeparationRequest request) {
        ProcessingStatus status = statusService.getMainStatus(request.getPrefix());
        if (status == ProcessingStatus.R || status == ProcessingStatus.A) {
            return ResponseEntity.accepted()
                    .body(Map.of("message", StatusService.MSG_RUNNING_GLOBAL));
        }
        sqsPublisherService.send(new SeparationMessage(request.getPrefix()));
        return ResponseEntity.accepted()
                .body(Map.of("message", "Processo de separação iniciado"));
    }

    @GetMapping("/{prefix}/totalizers")
    @Operation(summary = "Lista totalizadores por prefixo", description = "Retorna mensagem amigável para execução em andamento, ou lista de totalizadores quando finalizado.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Retorna mensagem ou lista de totalizadores")
    })
    public ResponseEntity<?> listTotalizers(
            @PathVariable String prefix,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        if (statusService.hasRunningProcess(prefix)) {
            return ResponseEntity.ok(Map.of("message", StatusService.MSG_RUNNING_GLOBAL));
        }
        ProcessingStatus status = statusService.getMainStatus(prefix);
        if (status == null) {
            return ResponseEntity.ok(Map.of("message", MSG_NOT_FOUND));
        }
        if (status == ProcessingStatus.R) {
            return ResponseEntity.ok(Map.of("message", MSG_RUNNING));
        }

        Page<SeparationTotalizerResponse> totalizers = totalizerQueryService.listByPrefix(prefix, page, size);
        if (totalizers.isEmpty()) {
            return ResponseEntity.ok(Map.of("message", MSG_NOT_FOUND));
        }
        return ResponseEntity.ok(Map.of(
                "content", totalizers.getContent(),
                "page", totalizers.getNumber(),
                "size", totalizers.getSize(),
                "totalElements", totalizers.getTotalElements(),
                "totalPages", totalizers.getTotalPages()));
    }

    @GetMapping("/{prefix}/status")
    @Operation(summary = "Retorna status de separação por prefixo", description = "Retorna o registro principal de separation_status para o prefixo informado, sem o campo id.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Registro de status por prefixo")
    })
    public ResponseEntity<?> getStatus(@PathVariable String prefix) {
        if (statusService.hasRunningProcess(prefix)) {
            return ResponseEntity.ok(Map.of("message", StatusService.MSG_RUNNING_GLOBAL));
        }
        SeparationStatusResponse status = statusService.getByPrefix(prefix);
        if (status == null) {
            return ResponseEntity.ok(Map.of("message", MSG_NOT_FOUND));
        }
        return ResponseEntity.ok(status);
    }

    @DeleteMapping("/{prefix}")
    @Operation(summary = "Exclui dados de separação por prefixo", description = "Remove arquivos S3 do prefixo e registros de totalizadores/status no banco. Rejeita se status for 'R' (em andamento).")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Dados removidos com sucesso"),
            @ApiResponse(responseCode = "409", description = "Processo em andamento — não é possível deletar")
    })
    public ResponseEntity<Map<String, String>> deletePrefix(@PathVariable String prefix) {
        ProcessingStatus status = statusService.getMainStatus(prefix);
        if (status == ProcessingStatus.R || status == ProcessingStatus.A) {
            return ResponseEntity.status(409).body(Map.of("message", StatusService.MSG_RUNNING_GLOBAL));
        }
        separationCleanupService.deleteAllDataByPrefix(prefix);
        return ResponseEntity.ok(Map.of("message", "Dados do prefixo removidos com sucesso"));
    }
}
