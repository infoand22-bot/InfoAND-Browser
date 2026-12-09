# InfoAND Browser

Cliente Android nativo para controlar o motor remoto Lightpanda. A interface Android não incorpora Chromium, Android WebView ou Gecko como motor de navegação.

- Package: `br.com.infoand.browser`
- Versão: 1.0.3 (versionCode 4)
- Min SDK: 25 (Android 7.1+)
- Alvo inicial: Samsung Galaxy Tab GT-P7300, Android 7.1.2, ARM32.
- Identidade visual: navy `#142235` / `#1b3048`, ciano `#28c5d8`, lima `#b6ed67`, fundo `#f3f6fa` e superfícies brancas.

## Interface

A tela inicial reúne pesquisa/endereço, atalhos de acesso, retomada do último endereço, favoritos e histórico. Na página remota, a captura ocupa a área principal e os comandos de voltar e recarregar permanecem no cabeçalho.

O menu está separado por finalidade:
- Navegação: página inicial, voltar e recarregar.
- Páginas salvas: salvar favorito, abrir favoritos e histórico.
- Dados locais: pausar/retomar o registro do histórico neste aparelho e apagar histórico/favoritos locais.
- Conexão: configurar token, testar conexão e informações do aplicativo.

A opção de histórico controla apenas o registro local do aplicativo. Ela não equivale a modo anônimo e não limpa cookies ou sessões do motor remoto. A limpeza apaga somente histórico, favoritos e último endereço salvos no aparelho.

## Conexão

O endereço HTTPS da API fica interno ao aplicativo e não é exibido nos campos, menus ou mensagens da interface. O usuário informa somente o token Bearer de acesso.

O cliente usa as rotas já previstas no contrato do projeto:
- `GET /api/status`
- `POST /api/browser/navigate` com JSON `url`
- `POST /api/browser/back`
- `POST /api/browser/reload`
- `POST /api/browser/click` com `x,y`
- `POST /api/browser/scroll` com `deltaX,deltaY`
- `GET /api/browser/screenshot` com JSON contendo imagem base64.

Nenhuma configuração do servidor é alterada por este projeto Android. As portas internas do bridge e do CDP devem continuar restritas a loopback.

## Engenharia reversa

O APK original armazenado em `reverse/original` foi identificado como cliente baseado em Android WebView. O relatório não encontrou nele uma implementação de Lightpanda ou um contrato de API reaproveitável. Por isso, a interface foi refeita sobre o cliente Android nativo já existente, preservando o caminho Lightpanda e sem reintroduzir WebView, Chromium ou Gecko.

## Build

GitHub Actions compila `assembleDebug` e publica o APK como artefato `InfoAND-Browser-debug`. A compilação confirma o código Android; o teste final de navegação depende da instalação no tablet e do funcionamento do serviço remoto já existente.
