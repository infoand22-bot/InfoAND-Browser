# Build do InfoAND Browser

Esta branch preserva o cliente Android nativo aprovado baseado no motor remoto Lightpanda. Não utiliza Chromium, Android WebView ou Gecko para renderizar as páginas.

## Conexão

- API HTTPS fixa: `https://137.131.202.180:3461`.
- O APK inclui o certificado público `InfoAND Browser API` e valida a conexão TLS com esse certificado; a validação do nome/IP continua ativa.
- O usuário informa somente o token de sessão Bearer em `⋮ > Configurações > Conexão com o motor Lightpanda`.
- Não há login, cadastro, domínio ou configuração manual de URL.
- A API interna permanece em `127.0.0.1:3460`; a porta CDP do Lightpanda permanece em loopback.

## Menu de três pontos

O menu contém início, atalhos, favoritos, histórico, navegação privada, limpeza dos dados locais, configurações, voltar, avançar, recarregar página, atualizar captura e teste de conexão com a API/Lightpanda.

## Build e validação

O workflow publica o APK debug ARM32. A compilação de CI valida o código Android; a validação final de uso depende de instalar no GT-P7300 e confirmar a conexão real, navegação, captura, toque e rolagem.
