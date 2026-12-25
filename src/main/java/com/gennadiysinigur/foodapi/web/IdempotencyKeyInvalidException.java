package com.gennadiysinigur.foodapi.web;

/** The Idempotency-Key can't be used, so a repeat of the request would make a copy. Nothing was saved. */
public class IdempotencyKeyInvalidException extends RuntimeException {
}
