package dev.crisscott.facturas.acceso;

import java.util.UUID;

/** El sistema de una empresa que envía facturas. Solo ve las suyas. */
public record Cliente(UUID id, String nombre) {}
