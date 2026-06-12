package com.bmad.separator.domain.model;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StringListConverterTest {

    private final StringListConverter converter = new StringListConverter();

    @Test
    void shouldSerializeListToJson() {
        String json = converter.convertToDatabaseColumn(List.of("a", "b", "c"));
        assertEquals("[\"a\",\"b\",\"c\"]", json);
    }

    @Test
    void shouldReturnEmptyArrayForNullList() {
        assertEquals("[]", converter.convertToDatabaseColumn(null));
    }

    @Test
    void shouldReturnEmptyArrayForEmptyList() {
        assertEquals("[]", converter.convertToDatabaseColumn(List.of()));
    }

    @Test
    void shouldDeserializeJsonToList() {
        List<String> result = converter.convertToEntityAttribute("[\"x\",\"y\"]");
        assertEquals(2, result.size());
        assertEquals("x", result.get(0));
        assertEquals("y", result.get(1));
    }

    @Test
    void shouldReturnEmptyListForNullJson() {
        List<String> result = converter.convertToEntityAttribute(null);
        assertNotNull(result);
        assertTrue(result.isEmpty());
    }

    @Test
    void shouldReturnEmptyListForBlankJson() {
        List<String> result = converter.convertToEntityAttribute("   ");
        assertNotNull(result);
        assertTrue(result.isEmpty());
    }

    @Test
    void shouldReturnEmptyListForMalformedJson() {
        List<String> result = converter.convertToEntityAttribute("not-valid-json");
        assertNotNull(result);
        assertTrue(result.isEmpty());
    }
}
