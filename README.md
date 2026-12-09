# InfoAND Browser

Cliente Android nativo para controlar o motor remoto Lightpanda. O APK não incorpora Chromium, Android WebView ou Gecko.

- Package: br.com.infoand.browser
- Min SDK: 25 (Android 7.1+)
- UI branca com navy #142235, ciano #28c5d8 e lima #b6ed67.

O primeiro corte implementa endereço/pesquisa, navegação remota, voltar/recarregar, captura remota, clique/rolagem e URL do servidor configurável.

A API HTTPS deve publicar POST /api/browser/navigate (JSON url), POST /api/browser/back, POST /api/browser/reload, POST /api/browser/click (x,y), POST /api/browser/scroll (deltaX,deltaY) e GET /api/browser/screenshot (JSON com imagem base64). Não exponha a porta interna do bridge. Rota HTTPS, autenticação e formato real da captura ainda precisam ser validados no servidor.

GitHub Actions compila assembleDebug e publica o APK como artefato.
