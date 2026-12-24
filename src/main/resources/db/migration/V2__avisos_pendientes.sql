alter table facturas
  add column xml bytea,
  drop constraint facturas_estado_check,
  add constraint facturas_estado_check check (estado in ('RECIBIDA', 'VALIDA', 'INVALIDA')),
  -- El XML se conserva solo mientras la factura espera su validación.
  add constraint facturas_xml_check check ((estado = 'RECIBIDA') = (xml is not null));

-- Facturas guardadas cuyo aviso todavía no confirma Kafka.
create table avisos_pendientes (
  folio     uuid        primary key references facturas (folio),
  creado_en timestamptz not null default now()
);

create index avisos_por_antiguedad on avisos_pendientes (creado_en);
