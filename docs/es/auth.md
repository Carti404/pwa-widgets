# Widgets autenticados — el handshake de bind

**🇬🇧 [English version](../en/auth.md)**

La app hub corre en su propio proceso Android y no puede leer las cookies ni
el almacenamiento del navegador. Los widgets con `"auth": true` se autentican
por tanto con un **token de scope widget** entregado por deep link.

## Flujo

```
Usuario (logueado en la PWA en Chrome)
   │ toca el enlace "Conectar widget" renderizado por la página de la PWA
   ▼
pwawidgets://bind?pwa=<origin>&tag=<tag>&data=<url>&token=<token>
   │ intent de Android → app hub
   ▼
El host guarda la vinculación → GET <data> con Authorization: Bearer <token>
```

## Implementar el enlace

1. Crea un endpoint emisor de tokens, ej. `POST /api/widgets/token` que
   requiera la sesión normal del usuario. Devuelve un token que sea:
   - de scope solo-lectura-widget — nunca la cookie de sesión, nunca acceso
     completo a la API,
   - revocable por usuario,
   - de larga duración (meses); la renovación ocurre re-vinculando.

2. Renderiza el enlace de bind para usuarios logueados cuyo manifest declara
   widgets `auth: true`:

   ```html
   <a id="connect-widget">Conectar widget</a>
   <script>
     const params = new URLSearchParams({
       pwa: location.origin,
       tag: "hoy",
       data: "https://api.tuapp.com/widgets/hoy.json",
       token: issuedToken
     });
     document.getElementById("connect-widget").href =
       `pwawidgets://bind?${params}`;
   </script>
   ```

3. En cada petición a `data`, verifica `Authorization: Bearer <token>` → `401`
   o `{ "state": "unbound" }` si no es válido; el host pedirá al usuario
   re-vincular.

## Fallback con App Link

Los enlaces de scheme propio pueden fallar en algunos contextos. TAMBIÉN
deberías registrar un App Link `https://` en tu propio dominio con los mismos
parámetros, ej. `https://tuapp.com/widget-bind?...`, que tu servidor puede
redirigir al scheme `pwawidgets://` o servir directamente a un host instalado
que verifique tu dominio.

## Notas de seguridad

- El token viaja dentro de un intent de Android — nunca queda en el historial
  del navegador, cabeceras referer, ni almacenamiento accesible por JS tras el
  toque.
- El host lo guarda en almacenamiento privado de la app. Nunca se coloca en un
  bundle de `RemoteViews` ni se registra en logs.
- Mantén la entropía del token ≥ 128 bits; trátalo como un token de reset de
  contraseña.
