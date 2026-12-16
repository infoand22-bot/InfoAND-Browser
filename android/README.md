# InfoAND Browser — Android

Navegador Android nativo com `android.webkit.WebView`. O aplicativo usa o provedor WebView selecionado pelo próprio Android nas Opções do desenvolvedor (por exemplo, Google WebView 119 ou Android WebView 61). Não depende do Chromium remoto, de CDP, de API de navegador hospedada ou de login em servidor.

## Recursos
- Barra de endereço/pesquisa sem exibir `about:blank`.
- Página inicial configurável no menu.
- Menu navegável: guias, favoritos, histórico, downloads, compartilhamento e configurações.
- Navegação voltar/avançar/início, atualização, modo computador e downloads.
- Favoritos e histórico persistidos localmente.
- HTTPS validado pelo WebView; erros de certificado são recusados.

## Compatibilidade
- Min SDK 23 (Android 6+; inclui Android 7.1.2/API 25).
- JDK 17 e Android SDK 35 para compilação.
- O motor efetivo depende do provedor WebView instalado e selecionado no Android. O APK não incorpora uma versão própria do Chromium/WebView.

## Build
`gradle assembleDebug`
