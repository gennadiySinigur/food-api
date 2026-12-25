package com.gennadiysinigur.foodapi.openapi;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Adds openapi-notes.yaml to the description read from the code. A note only
 * says more. One that contradicts the code, or is about a path or a field that
 * the code no longer has, is an error, so a note can't hide a change.
 */
final class OpenApiNotes {
    private OpenApiNotes() {
    }

    static void add(Map<String, Object> notes, Map<String, Object> description) {
        add(notes, description, List.of());
    }

    @SuppressWarnings("unchecked")
    private static void add(Map<String, Object> notes, Map<String, Object> known, List<String> place) {
        notes.forEach((key, note) -> {
            List<String> here = Stream.concat(place.stream(), Stream.of(key)).toList();
            Object value = known.get(key);
            if (value == null) {
                if (isUpToTheCode(place, note)) {
                    throw new IllegalStateException("The code has no " + here + ", but openapi-notes.yaml describes it");
                }
                known.put(key, note);
            } else if (value instanceof Map<?, ?> && note instanceof Map<?, ?>) {
                add((Map<String, Object>) note, (Map<String, Object>) value, here);
            } else if (key.equals("parameters")) {
                add(byName(note), byName(value), here);
            } else if (key.equals("type") && note instanceof List<?> types && types.contains(value)) {
                // The code says "string", the note adds that it may be null.
                known.put(key, note);
            } else if (!value.equals(note)) {
                throw new IllegalStateException(
                        "%s is %s in the code, but %s in openapi-notes.yaml".formatted(here, value, note));
            }
        });
    }

    /** Only the code can add a path, a method, a parameter, a field, or a schema that the note doesn't define itself. */
    private static boolean isUpToTheCode(List<String> place, Object note) {
        if (place.isEmpty()) {
            return false;
        }
        String parent = place.getLast();
        return place.getFirst().equals("paths") && place.size() <= 2
                || parent.equals("parameters")
                || parent.equals("properties")
                || parent.equals("schemas") && !(note instanceof Map<?, ?> schema && schema.containsKey("type"));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> byName(Object parameters) {
        Map<String, Object> byName = new LinkedHashMap<>();
        ((List<Map<String, Object>>) parameters).forEach(p -> byName.put((String) p.get("name"), p));
        return byName;
    }
}
