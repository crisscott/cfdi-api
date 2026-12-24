-- Regresa a la espera las facturas en ERROR y crea su aviso pendiente. Es una sola instrucción, así
-- que ocurren las dos cosas o ninguna.
with reintentadas as (
  update facturas set estado = 'RECIBIDA' where estado = 'ERROR' returning folio
)
insert into avisos_pendientes (folio) select folio from reintentadas;
