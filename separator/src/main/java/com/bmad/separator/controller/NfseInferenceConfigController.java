package com.bmad.separator.controller;

import com.bmad.separator.controller.dto.NfseInferenceConfigResponse;
import com.bmad.separator.controller.dto.NfseInferenceConfigUpdateRequest;
import com.bmad.separator.domain.service.NfseInferenceConfigService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller de configuração global da fase 2 (inferência NFS-e).
 *
 * Endpoints GET/PUT para consultar e atualizar threshold de confiança.
 */
@RestController
@RequestMapping("/api/v1/nfse-inference/config")
@Tag(name = "NFS-e Config", description = "Gestão da configuração de inferência NFS-e")
@RequiredArgsConstructor
public class NfseInferenceConfigController {

    private final NfseInferenceConfigService configService;

    /**
     * Retorna configuração atual de inferência.
     *
     * @return 200 com NfseInferenceConfigResponse
     */
    @GetMapping
    @Operation(summary = "Retorna configuração de inferência NFS-e")
    public ResponseEntity<NfseInferenceConfigResponse> getConfig() {
        return ResponseEntity.ok(configService.getConfig());
    }

    /**
     * Atualiza threshold de confiança.
     *
     * @param request NfseInferenceConfigUpdateRequest com novo threshold
     * @return 200 com config atualizada
     */
    @PutMapping
    @Operation(summary = "Atualiza threshold de confiança para inferência NFS-e")
    public ResponseEntity<NfseInferenceConfigResponse> update(
            @Valid @RequestBody NfseInferenceConfigUpdateRequest request) {
        return ResponseEntity.ok(configService.update(request.getConfidenceThreshold()));
    }
}
