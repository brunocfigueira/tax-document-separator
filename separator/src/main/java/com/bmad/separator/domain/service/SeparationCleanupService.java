package com.bmad.separator.domain.service;

import com.bmad.separator.domain.enums.DocumentType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Orquestrador de limpeza de dados de um lote (prefixo).
 *
 * Remove: arquivos origem, arquivos processados (XML/TXT/UNKNOWN), registros de status e totalizadores.
 */
@Service
@RequiredArgsConstructor
public class SeparationCleanupService {

    private static final String SOURCE_FILES_FOLDER = "/files/";
    private static final String TARGET_XML_FOLDER = "/files/xml/";
    private static final String TARGET_TXT_FOLDER = "/files/txt/";
    private static final String TARGET_UNKNOWN_FOLDER = "/files/unknown/";

    private final S3Service s3Service;
    private final TotalizerService totalizerService;
    private final StatusService statusService;

    /**
     * Deleta todos os dados S3 e registros DB de um prefixo.
     *
     * Processa: origem (files/) → saídas XML → saídas TXT (EFD) → saídas UNKNOWN →
     * totalizadores → status. Transacional: falha em qualquer etapa aborta tudo.
     *
     * @param prefix identificador do lote
     */
    @Transactional
    public void deleteAllDataByPrefix(String prefix) {
        s3Service.deleteAllObjects(prefix + SOURCE_FILES_FOLDER);
        for (DocumentType type : DocumentType.values()) {
            if (type == DocumentType.EFD) {
                s3Service.deleteAllObjects(prefix + TARGET_TXT_FOLDER + type.folder() + "/");
            } else if (type == DocumentType.UNKNOWN) {
                s3Service.deleteAllObjects(prefix + TARGET_UNKNOWN_FOLDER);
            } else {
                s3Service.deleteAllObjects(prefix + TARGET_XML_FOLDER + type.folder() + "/");
            }
        }
        totalizerService.deleteByPrefix(prefix);
        statusService.deleteByPrefix(prefix);
    }
}

