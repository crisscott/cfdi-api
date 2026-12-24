-- Para contar las facturas sin resultado sin recorrer las demás, que son casi todas.
create index facturas_sin_resultado on facturas (estado) where estado in ('RECIBIDA', 'ERROR');
