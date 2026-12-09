# InfoAND Browser — Android

Cliente Android em Kotlin para acessar o motor Lightpanda por WebSocket/CDP. A interface apresenta texto extraído, HTML, links/JSON e console; não renderiza pixels e não usa Android WebView nem Chromium.

## Requisitos e build
- Android Studio com JDK 17.
- Android SDK 35 para compilação.
- Min SDK 23 (compatível em nível de API com Android 7.1.2 / API 25).
- Abra esta pasta `android/` no Android Studio e execute `app > assembleDebug`.

## Conexão
No menu do app, informe um endpoint browser-level WebSocket, preferencialmente `wss://SEU_DOMINIO/cdp/`. O token opcional é enviado como parâmetro de consulta `token`.

## Segurança e infraestrutura
O Lightpanda identificado no servidor escuta em `127.0.0.1:9222`; a API auxiliar em `127.0.0.1:3460`. Esses endereços são loopback do VPS, não acessíveis diretamente pelo tablet. É necessário um proxy WSS autenticado. Não exponha a porta CDP diretamente à Internet. Este projeto não altera o servidor.

## Limitações conhecidas
- A implementação pressupõe suporte do build Lightpanda aos comandos `Target.createTarget`, `Target.attachToTarget(flatten=true)`, `Page.*` e `Runtime.*`; confirmar contra a versão instalada.
- Aguarda eventos de carregamento com timeout, não promete network-idle.
- Histórico fica em memória e as abas são modos de visualização, não targets simultâneos.
- Ainda requer compilação e teste real no tablet; este commit não representa APK homologado.
