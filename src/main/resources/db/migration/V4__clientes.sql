create table clientes (
  id        uuid        primary key default gen_random_uuid(),
  nombre    text        not null unique check (nombre <> ''),
  creado_en timestamptz not null default now()
);

-- De cada clave se guarda solo su SHA-256: con él se reconoce, pero no se puede recuperar.
create table claves (
  id          int         generated always as identity primary key,
  cliente_id  uuid        not null references clientes (id),
  hash        bytea       not null unique,
  creada_en   timestamptz not null default now(),
  revocada_en timestamptz
);

alter table facturas add column cliente_id uuid references clientes (id);

-- Las facturas de antes de los clientes quedan a nombre de uno. No tiene clave hasta que se le cree.
insert into clientes (nombre) select 'anterior' where exists (select from facturas);
update facturas set cliente_id = (select id from clientes where nombre = 'anterior');
alter table facturas alter column cliente_id set not null;

-- Todo listado es de un cliente.
drop index facturas_recientes;
drop index facturas_por_estado;
create index facturas_recientes on facturas (cliente_id, recibida_en desc, folio);
create index facturas_por_estado on facturas (cliente_id, estado, recibida_en desc, folio);
