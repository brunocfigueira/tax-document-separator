package com.bmad.separator.domain.model;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.util.ArrayList;
import java.util.List;

/**
 * Conversor JPA: serializa/desserializa List&lt;String&gt; para/de JSON armazenado em TEXT.
 *
 * Utilizado para armazenar listas de tags, namespaces e padrões nos layouts NFS-e.
 * Falhas de desserialização retornam listas vazias em vez de null.
 */
@Converter
public class StringListConverter implements AttributeConverter<List<String>, String> {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final TypeReference<List<String>> TYPE_REF = new TypeReference<>() {};

    /**
     * Serializa lista de strings para JSON.
     *
     * @param list lista a serializar
     * @return JSON (ou "[]" se null/vazia ou erro)
     */
    @Override
    public String convertToDatabaseColumn(List<String> list) {
        if (list == null || list.isEmpty()) return "[]";
        try {
            return MAPPER.writeValueAsString(list);
        } catch (JsonProcessingException e) {
            return "[]";
        }
    }

    /**
     * Desserializa JSON para lista de strings.
     *
     * @param json JSON string
     * @return lista (vazia se null/branco/erro)
     */
    @Override
    public List<String> convertToEntityAttribute(String json) {
        if (json == null || json.isBlank()) return new ArrayList<>();
        try {
            return MAPPER.readValue(json, TYPE_REF);
        } catch (JsonProcessingException e) {
            return new ArrayList<>();
        }
    }
}
