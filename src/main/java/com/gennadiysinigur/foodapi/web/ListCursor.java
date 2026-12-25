package com.gennadiysinigur.foodapi.web;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.UUID;

/**
 * A place in the list of recipes: right after the recipe with this date and id.
 * It stays good when that recipe is deleted or new ones are added.
 *
 * A client gets it as text that it only sends back, so what is inside may change.
 */
public record ListCursor(Instant createdDate, UUID id) {
    /** @throws CursorInvalidException when the text is not from {@link #text()}. */
    public static ListCursor parse(String text) {
        try {
            String[] parts = new String(Base64.getUrlDecoder().decode(text), StandardCharsets.UTF_8).split(" ");
            return new ListCursor(Instant.parse(parts[0]), UUID.fromString(parts[1]));
        } catch (IllegalArgumentException | DateTimeParseException | ArrayIndexOutOfBoundsException ex) {
            throw new CursorInvalidException();
        }
    }

    public String text() {
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString((createdDate + " " + id).getBytes(StandardCharsets.UTF_8));
    }
}
