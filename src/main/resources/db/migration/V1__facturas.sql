create table facturas (
  folio       uuid        primary key,
  estado      text        not null check (estado in ('VALIDA', 'INVALIDA')),
  recibida_en timestamptz not null default now()
);

-- El folio desempata las facturas recibidas en el mismo instante, para que las páginas no se repitan.
create index facturas_recientes on facturas (recibida_en desc, folio);
create index facturas_por_estado on facturas (estado, recibida_en desc, folio);

create table hallazgos (
  folio      uuid not null references facturas (folio),
  orden      int  not null,
  codigo     text not null,
  severidad  text not null check (severidad in ('ERROR', 'AVISO')),
  ruta       text,
  mensaje    text not null,
  referencia text not null,
  esperado   text,
  encontrado text,
  detalle    text,
  primary key (folio, orden)
);
