# El contrato del endpoint `data`

**🇬🇧 [English version](../en/data-contract.md)**

## Petición

```
GET <data>
Accept: application/vnd.pwawidgets+json, application/json
Authorization: Bearer <token>        # solo cuando el widget tiene auth: true
If-None-Match: <etag>                # cuando el host tiene copia en caché
```

- Solo HTTPS.
- El host envía un `User-Agent` identificándose (`PWAWidgets/<version>`);
  puedes incluirlo en una allowlist.
- Nunca se envían cookies. La autenticación es exclusivamente el token
  vinculado.

## Respuesta

`200 OK`, cuerpo JSON ≤ 64 KB (tope recomendado). `304` en peticiones
condicionales. Todo el texto se renderiza como texto plano — el markup se
elimina.

| Campo | Tipo | Notas |
| --- | --- | --- |
| `template` | string | Opcional; sobreescribe el template del manifest en esta respuesta |
| `title` | string | Cabecera del widget |
| `updated_at` | ISO 8601 | Informativo |
| `expires` | ISO 8601 | El host evita refetches antes de esta hora |
| `state` | enum | `"ok"`, `"empty"`, `"error"`, `"unbound"` |
| `accent` | `#RRGGBB` | Color de tema: títulos, divisores, puntos, valores `stat`, botones |
| `background` | `#RRGGBB` | Color de fondo de la tarjeta (por defecto: tema día/noche) |
| `text_color` | `#RRGGBB` | Color de texto principal; el muted deriva al 65% alfa |
| `progress` | número | 0.0–1.0 → barra de progreso nativa (en `text`/`stat`) |
| `actions` | array | Hasta 2 botones: `{ "label": "Abrir", "url": "https://…" }` o `{ "label": "Refrescar", "action": "refresh" }` |

`unbound` indica al host que el token no es válido — mostrará UI de
re-vinculación. Devuelve `401` con el mismo efecto si prefieres semántica HTTP
pura.

### `text`

```json
{ "title": "Estado", "body": "Todos los sistemas operativos", "footer": "comprobado hace 2 min" }
```

### `list`

```json
{
  "title": "Próximos trenes",
  "items": [
    { "title": "08:12 → Central", "subtitle": "Vía 4", "icon": "https://api.ejemplo.com/i/tren.png", "click": "https://ejemplo.com/salidas/0812" }
  ]
}
```

`items` se renderiza como colección con scroll vertical. `subtitle`, `icon`
(bitmap HTTPS como miniatura), `value` (texto de acento alineado a la derecha
— horas, precios, conteos) y `click` son opcionales por ítem.

### `stat`

```json
{ "label": "Pasos hoy", "value": "8.432", "unit": "pasos",
  "trend": { "direction": "up", "text": "+6%" }, "progress": 0.84 }
```

`trend.direction` es `"up"`, `"down"` o `"flat"` (flecha); `trend.text` es
cualquier etiqueta corta junto a la flecha.

### `image`

```json
{ "title": "Puerta principal", "image": "https://api.ejemplo.com/cam/frente.jpg", "alt": "Captura de cámara" }
```

`image` debe ser HTTPS. El host la fetchea directamente; configura cabeceras
de caché adecuadas y asume que se cachea entre refrescos.

## Errores

- Respuesta no-2xx → el host mantiene el último payload bueno y reintenta en
  el siguiente ciclo.
- JSON malformado o `template` desconocido → el widget muestra estado no
  disponible.
- Endpoints lentos: el timeout de fetch es ~10 s. Mantén payloads pequeños y
  rápidos — esto corre con presupuesto de batería.
