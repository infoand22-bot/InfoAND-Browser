# Build do InfoAND Browser

Esta branch refaz a interface do cliente Android nativo Lightpanda. Não utiliza Chromium, Android WebView ou Gecko como motor de navegação.

## Compatibilidade

- Android mínimo: 7.1 (API 25).
- Package: `br.com.infoand.browser`.
- Version: 1.0.3 / versionCode 4.
- Compatibilidade pretendida: ARM32, incluindo o Galaxy Tab GT-P7300 com Android 7.1.2.

## Interface e menus

A tela inicial possui campo de pesquisa/endereço, atalhos, retomada do último endereço e acesso rápido a favoritos e histórico. A captura da página remota substitui a tela inicial após a navegação.

O menu apresenta:
1. **Navegação:** página inicial, voltar e recarregar.
2. **Páginas salvas:** salvar página nos favoritos, abrir favoritos e histórico.
3. **Dados locais:** pausar/retomar o histórico local e apagar histórico/favoritos locais.
4. **Conexão e acesso:** salvar token Bearer, testar a conexão e consultar informações do aplicativo.

A indicação de histórico pausado refere-se somente ao aparelho. Não deve ser apresentada como navegação anônima, pois não apaga estado remoto, cookies ou sessões. O comando de limpeza também atua somente nos dados locais.

## Conexão

O endereço da API HTTPS é fixo no código e oculto da interface. O usuário fornece somente o token de acesso. Não há campo para domínio, IP ou porta.

O cliente usa as rotas previstas pelo projeto para status, navegação, voltar, recarga, clique, rolagem e captura. Este repositório não realiza alterações no servidor, no Nginx, no firewall, nos certificados ou no serviço Lightpanda.

## Engenharia reversa do APK original

O artefato em `reverse/original/InfoAND-Browser-debug.apk` foi identificado como baseado em Android WebView. Ele não continha a implementação nativa Lightpanda nem uma API remota reaproveitável. O código atual mantém o cliente nativo Lightpanda e refaz apenas a experiência Android.

## Build e validação

O workflow executa `gradle --no-daemon assembleDebug` e publica `app/build/outputs/apk/debug/app-debug.apk` como artefato `InfoAND-Browser-debug`.

A compilação de CI valida o build. A validação completa exige instalar o APK no GT-P7300 e confirmar conexão, navegação, captura, toque e rolagem contra o servidor que já existe.
