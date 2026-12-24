# Contrato de la API

Los errores usan `application/problem+json` (RFC 9457), con `status`, `title` y `detail`.

Toda petición lleva la clave del cliente, y cada cliente ve solo sus facturas:

```text
Authorization: Bearer CLAVE
```

Si la clave falta, no existe o está revocada, cualquier ruta responde 401. Eso se revisa antes que lo demás.

## `POST /facturas`

Cuerpo: el XML, con `Content-Type: application/xml` o `text/xml`. Máximo 2 MB (2 × 1024 × 1024 bytes).

| Respuesta | Cuándo |
| --- | --- |
| 202, con `Location: /facturas/{folio}` y `{"folio": "…"}` | Se recibió |
| 400 | Cuerpo vacío |
| 413 | Más de 2 MB |
| 415 | No dice ser XML |
| 500 | Falla inesperada; no se guardó nada |

La validación ocurre después, en segundo plano. El resultado se consulta con el folio.

## `POST /lotes`

Cuerpo: `multipart/form-data`, con 1 a 100 archivos en el campo `facturas`, de hasta 2 MB cada uno.

```json
{ "facturas": [{ "archivo": "enero.xml", "folio": "…" }] }
```

Los folios vienen en el orden en que se enviaron los archivos. El lote se acepta completo o se rechaza completo.

| Respuesta | Cuándo |
| --- | --- |
| 202 | Se recibieron todas |
| 400 | No trae facturas, trae un archivo vacío o más de 100, o está mal formado |
| 413 | Un archivo pasa de 2 MB, o son muchos más de 100 |
| 415 | No es `multipart/form-data` |

## `GET /facturas/{folio}`

```json
{
  "folio": "0d0f6d0e-6c0b-4b8e-9a51-0c7d5a1f2b11",
  "estado": "INVALIDA",
  "recibidaEn": "2026-12-24T01:30:00Z",
  "hallazgos": [
    {
      "codigo": "IMP-002",
      "severidad": "ERROR",
      "ruta": "/cfdi:Comprobante/…/@Importe",
      "mensaje": "…",
      "referencia": "…",
      "esperado": "100.00",
      "encontrado": "90.00"
    }
  ]
}
```

`estado` es `RECIBIDA` mientras espera su validación, y después `VALIDA` o `INVALIDA`. Si no se pudo procesar tras los reintentos, es `ERROR`, que no dice nada sobre la factura. En `RECIBIDA` y `ERROR`, `hallazgos` viene vacío.

Los campos sin valor se omiten. Responde 404 si el folio no existe o es de otro cliente, y 400 si no es un UUID.

## `GET /facturas`

Parámetros opcionales: `estado` (`RECIBIDA`, `VALIDA`, `INVALIDA` o `ERROR`), `pagina` (desde 0) y `tamano` (de 1 a 100; 20 si se omite).

```json
{ "facturas": [{ "folio": "…", "estado": "INVALIDA", "recibidaEn": "…" }], "pagina": 0, "tamano": 20, "total": 1 }
```

Responde 400 si un parámetro no es válido.
