# InfoAND Remote Browser Plugin

Integração web para abrir no navegador AOSP original do Galaxy Tab P7300 (Android 7.1.2). Não instala outro navegador e não substitui o Browser/WebView do sistema.

## Arquitetura

- O Browser original abre `/browser-plugin/` no domínio HTTPS já usado pelo InfoAND.
- A página exibe capturas PNG geradas pelo Chromium remoto e encaminha toque, rolagem, voltar, atualizar e navegação pela API existente.
- O gateway Node escuta somente em `127.0.0.1:3461`, injeta `INFOAND_BROWSER_API_TOKEN` no lado do servidor e nunca envia o token mestre ao JavaScript.
- O CDP continua restrito ao loopback na porta 9222.

## Segurança obrigatória

O plugin não deve ser publicado aberto. Restrinja as duas rotas Nginx ao IP público do tablet/rede confiável. O gateway também exige `INFOAND_BROWSER_PLUGIN_ALLOWED_IPS` com os mesmos IPs. Se a rede móvel mudar de IP, atualize a lista. Não coloque o token no HTML, URL, query string ou JavaScript.

## Variáveis de ambiente

- `INFOAND_BROWSER_API_TOKEN`: mesmo token já usado pelo serviço/API existente.
- `INFOAND_BROWSER_PLUGIN_ALLOWED_IPS`: lista separada por vírgula de IPs públicos permitidos.
- `INFOAND_BROWSER_API_ORIGIN`: padrão `http://127.0.0.1:3460`.
- `INFOAND_BROWSER_PLUGIN_HOST`: padrão `127.0.0.1`.
- `INFOAND_BROWSER_PLUGIN_PORT`: padrão `3461`.

Requer Node.js 18+ (usa fetch nativo). Nenhuma dependência npm adicional.

## Rotas consumidas

`POST /api/browser/navigate`, `GET /api/browser/screenshot`, `GET /api/browser/state`, `POST /api/browser/touch`, `POST /api/browser/key`, `POST /api/browser/text`, `POST /api/browser/back`, `POST /api/browser/reload`, `POST /api/browser/forward`.

## Limitações honestas

O Android Browser/WebView antigo não ganha um motor Chromium local nem passa a aceitar extensões Chrome. Esta página funciona como plugin web/ponte: a renderização acontece no servidor e a imagem é apresentada no tablet. Campos de formulário complexos, teclado dentro da página, downloads, áudio/vídeo interativo e microfone ainda precisam de rotas específicas no backend. As guias não são sessões independentes.
