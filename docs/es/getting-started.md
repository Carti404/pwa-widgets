# Primeros pasos — añade un widget a tu PWA

**🇬🇧 [English version](../en/getting-started.md)**

Necesitas tres cosas: una entrada `widgets` en tu manifest, un endpoint `data`
que devuelva JSON, y la app hub instalada en el dispositivo del usuario.

## 1. Declara el widget

Añade el miembro `widgets` a tu `manifest.json`. Los navegadores que no lo
conocen lo ignoran de forma segura.

```json
{
  "widgets": [
    {
      "name": "Hoy",
      "description": "Un resumen de tu día",
      "tag": "hoy",
      "template": "list",
      "data": "https://api.tuapp.com/widgets/hoy.json",
      "update": 3600,
      "auth": false
    }
  ]
}
```

Referencia completa de campos: [spec/explainer.es.md](../../spec/explainer.es.md#campos).
Valídalo cuando quieras con `spec/widgets-manifest.schema.json` o la
herramienta MCP `validate_widgets`.

## 2. Implementa el endpoint `data`

`GET https://api.tuapp.com/widgets/hoy.json` debe devolver `200` con un cuerpo
JSON que corresponda a tu template. Un archivo estático también vale — `data`
puede apuntar a cualquier URL HTTPS, así que un JSON generado en build es un
widget válido.

```json
{
  "title": "Hoy",
  "items": [
    { "title": "09:00 Standup", "subtitle": "Sala 2" },
    { "title": "13:00 Dentista", "subtitle": "Dra. Ruiz" }
  ],
  "state": "ok"
}
```

Detalles del contrato y los cuatro templates (`text`, `list`, `stat`,
`image`): [data-contract.md](data-contract.md).

## 3. (Solo si `auth: true`) Emite tokens de widget

La app hub no puede ver la sesión del navegador del usuario. Ofrece un enlace
"Conectar widget" que entregue un token de scope limitado a la app:

```html
<a href="pwawidgets://bind?pwa=https%3A%2F%2Ftuapp.com&tag=hoy&data=https%3A%2F%2Fapi.tuapp.com%2Fwidgets%2Fhoy.json&token=WIDGET_TOKEN">
  Conectar widget
</a>
```

Genera `WIDGET_TOKEN` en el servidor para el usuario logueado — con scope de
widget, revocable, nunca la cookie de sesión. Detalles: [auth.md](auth.md).

## 4. Pruébalo

- Instala la app hub en un dispositivo Android (o emulador).
- En la app hub, pega la URL de tu PWA. La app fetchea el manifest y lista los
  widgets declarados.
- Mantén pulsado el launcher → Widgets → elige el tuyo.
- Observa las peticiones a `data` llegar a tu endpoint según el calendario de
  refresco.

## Desarrollo sin dispositivo

El servidor MCP puede inspeccionar y validar todo excepto el renderizado:

```bash
cd packages/mcp-server && npm install && npm start
```

Herramientas: `inspect_pwa` (fetch + parse del manifest de una PWA real),
`validate_widgets` (chequeo contra el schema), `scaffold_widget` (genera el
fragmento de manifest), `preview_data` (fetchea tu endpoint `data` y comprueba
la forma del payload), `build_bind_link` (genera el deep link de auth).
