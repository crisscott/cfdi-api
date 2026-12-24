alter table facturas
  drop constraint facturas_estado_check,
  drop constraint facturas_xml_check,
  add constraint facturas_estado_check
    check (estado in ('RECIBIDA', 'VALIDA', 'INVALIDA', 'ERROR')),
  -- El XML se conserva mientras no haya un resultado: hace falta para reintentar una factura en ERROR.
  add constraint facturas_xml_check
    check ((estado in ('RECIBIDA', 'ERROR')) = (xml is not null));
