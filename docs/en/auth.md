# Authenticated widgets — the bind handshake

**🇪🇸 [Versión en español](../es/auth.md)**

The hub app runs in its own Android process and cannot read the browser's
cookies or storage. Widgets with `"auth": true` therefore authenticate with a
**widget-scoped token** handed over by deep link.

## Flow

```
User (logged into PWA in Chrome)
   │ taps "Connect widget" link rendered by the PWA page
   ▼
pwawidgets://bind?pwa=<origin>&tag=<tag>&data=<url>&token=<token>
   │ Android intent → hub app
   ▼
Hub stores binding → GET <data> with Authorization: Bearer <token>
```

## Implementing the link

1. Create a token-issuing endpoint, e.g. `POST /api/widgets/token` requiring
   the user's normal session. Return a token that is:
   - scoped to widget reads only — never the session cookie, never full API
     access,
   - revocable per user,
   - long-lived (months); refresh happens by re-binding.

2. Render the bind link for logged-in users whose manifest declares
   `auth: true` widgets:

   ```html
   <a id="connect-widget">Connect widget</a>
   <script>
     const params = new URLSearchParams({
       pwa: location.origin,
       tag: "today",
       data: "https://api.yourapp.com/widgets/today.json",
       token: issuedToken
     });
     document.getElementById("connect-widget").href =
       `pwawidgets://bind?${params}`;
   </script>
   ```

3. On every `data` request, verify `Authorization: Bearer <token>` → `401` or
   `{ "state": "unbound" }` when invalid; the host will ask the user to
   re-bind.

## App Link fallback

Custom-scheme links can fail in some contexts. You SHOULD also register an
`https://` App Link on your own domain carrying the same parameters, e.g.
`https://yourapp.com/widget-bind?...`, which your server can either redirect
to the `pwawidgets://` scheme or serve directly to an installed host that
verifies your domain.

## Security notes

- The token travels inside an Android intent — it is never in browser history,
  referer headers, or JS-accessible storage after the tap.
- Hosts store it in app-private storage. It is never placed in a `RemoteViews`
  bundle and never logged.
- Keep token entropy ≥ 128 bits; treat it like a password reset token.
