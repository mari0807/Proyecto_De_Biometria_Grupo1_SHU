# Subir QueAire a InfinityFree (`queaire.infinityfreeapp.com`)

## Estructura en `htdocs`

```
htdocs/
  user.html, admin.html, perfil.html, index.html, *.css, logo.png, js/...
  config.php          ← copia de servidor/config.infinityfree.example.php (rellenada)
  src/                ← carpeta servidor/src completa
  api/                ← contenido de servidor/public
    index.php
    .htaccess
    perfiles/
```

La API queda en: `https://queaire.infinityfreeapp.com/api/`

## Pasos en File Manager

1. Entra en **File Manager** → carpeta **htdocs**.
2. Borra el `index.html` / `default` de bienvenida si molesta.
3. Sube **todo** lo de `Pagina web/` a `htdocs/` (html, css, js, logo…).
4. Crea carpetas `src` y `api` en `htdocs`.
5. Sube `servidor/src/` → `htdocs/src/`.
6. Sube `servidor/public/index.php`, `.htaccess` y carpeta `perfiles` → `htdocs/api/`.
7. Sube un `config.php` (desde el example) a `htdocs/config.php` con tu password MySQL.

## Comprobar

- Web: `https://queaire.infinityfreeapp.com/user.html`
- API (debe responder JSON): `https://queaire.infinityfreeapp.com/api/mapa` (401 sin token = bien)

## Android

En login, Servidor: `https://queaire.infinityfreeapp.com`
