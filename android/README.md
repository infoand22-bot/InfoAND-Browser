# InfoAND Browser — Android

Navegador Android InfoAND com renderização remota pelo Chromium headless da VM, usando a API HTTP do InfoAND Browser. O APK recebe capturas PNG da página e encaminha navegação, cliques e rolagem ao Chromium via backend/CDP.

## Compatibilidade
- Min SDK 23 (Android 6+; inclui Android 7.1.2/API 25).
- JDK 17 e Android SDK 35 para compilação.
- Interface principal preserva a barra InfoAND; os painéis técnicos de texto, HTML, links e console foram removidos.

## API esperada
Base HTTPS: https://wequilibriobemestar.sytes.net/browser-api
- POST /api/browser/navigate { "url": "https://..." }
- GET /api/browser/screenshot -> { "ok": true, "format": "png", "data": "<base64>" }
- GET /api/browser/state
- POST /api/browser/click { "x": 0, "y": 0 }
- POST /api/browser/scroll { "x": 0, "y": 0, "deltaX": 0, "deltaY": 0 }
- POST /api/browser/back, /reload, /forward

O prefixo `/browser-api/` é a rota HTTPS já existente e encaminha para o serviço local na porta 3460. O endpoint CDP 9222 permanece apenas em loopback na VM. A API administrativa usa Bearer token; não inserir esse segredo no APK. O proxy HTTPS deve autorizar o aplicativo e encaminhar a autenticação server-side antes de disponibilizar estas rotas ao cliente.
