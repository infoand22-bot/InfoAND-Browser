# InfoAND Browser AOSP — Android

Novo aplicativo independente inspirado no fluxo do navegador AOSP do Android 7.1.2. Mantém uma interface nativa leve no tablet e usa o Chromium headless remoto do INFOAND-VNIC como motor de renderização.

## Identidade e compatibilidade
- Pacote separado: `br.com.infoand.browser.aosp` (não substitui o Browser original nem o APK anterior).
- Android 7.1.2 / API 25, ARM32 `armeabi-v7a`.
- Min SDK 23; target SDK 28.
- Tela de navegação remota com captura PNG, toques, rolagem, endereço e ações.
- Recebe links via `ACTION_VIEW` e texto/URLs via `ACTION_SEND`, permitindo abrir links compartilhados pelo navegador original.

## Motor e conexão
- Chromium remoto: serviço existente do INFOAND-VNIC.
- Base HTTPS: `https://wequilibriobemestar.sytes.net/browser-api`.
- API local do servidor: porta 3460; CDP permanece em loopback na porta 9222.
- O cliente envia `Authorization: Bearer` usando o secret de compilação `INFOAND_BROWSER_API_TOKEN`.
- O workflow injeta o secret durante a compilação; não registrar o valor do token em código, logs ou documentação.

## Rotas consumidas
- `POST /api/browser/navigate`
- `GET /api/browser/screenshot`
- `GET /api/browser/state`
- `POST /api/browser/click`
- `POST /api/browser/scroll`
- `POST /api/browser/back`, `/reload`, `/forward`
- `POST /api/browser/private`

## Compilação
GitHub Actions executa `gradle assembleDebug` e publica o artefato `infoand-browser-debug`. O pacote AOSP tem applicationId próprio para coexistir com o APK anterior.

## Limitações conhecidas
A imagem da página é renderizada no servidor e exibida no tablet. Favoritos e histórico ficam no armazenamento local do app. As guias atuais são controles locais da interface e ainda não representam sessões Chromium independentes no backend. Downloads, áudio/vídeo interativo e microfone precisam de endpoints específicos no backend antes de serem anunciados como suportados.
