package com.bmad.separator.domain.enums;

/**
 * Estados possíveis de um processo de separação de documentos fiscais.
 *
 * Transições: null → R → (A → D ou E)
 */
public enum ProcessingStatus {
    /** Running — processo de separação fase 1 em andamento. */
    R,
    /** Analysis — fase 2 (inferência NFS-e) em andamento. */
    A,
    /** Done — processo concluído com sucesso. */
    D,
    /** Error — processo falhou com erro. */
    E
}

