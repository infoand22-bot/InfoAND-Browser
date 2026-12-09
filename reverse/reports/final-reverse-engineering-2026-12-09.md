# Auditoria final do APK original e correção da conexão

Data: 2026-12-09

## Artefato examinado

- Arquivo: `reverse/original/InfoAND-Browser-debug.apk`
- SHA-256: `99eae82860adfb2698974c13ed9861881505901f286d75ef73e1498a3c44c5ed`
- O APK contém `classes.dex`, `classes2.dex`, `AndroidManifest.xml` e o recurso `res/raw/infoand_browser_cert.pem`.

## Resultado da engenharia reversa

O APK examinado não é o cliente nativo Lightpanda. As referências encontradas em `classes2.dex` incluem:

- `android.webkit.WebView`
- `android.webkit.WebViewClient`
- `android.webkit.WebChromeClient`
- `android.webkit.WebSettings`
- `android.webkit.CookieManager`
- `android.webkit.WebView$WebViewTransport`

A página inicial e os atalhos estão incorporados ao APK; as páginas externas são abertas pelo WebView do próprio Android. Na inspeção de strings não foram encontrados host/API, endpoints, portas 3460/3461/9222, cabeçalho Bearer ou referências Lightpanda. Portanto, o APK anexado não comprova uma conexão com o motor remoto Lightpanda. Se existe outro APK funcional que usa Lightpanda, ele não é este artefato e precisa ser comparado separadamente.

## Certificado encontrado

O recurso `infoand_browser_cert.pem` contém um certificado autoassinado com:

- Subject/Issuer: `CN=InfoAND Browser API`
- SAN IP: `137.131.202.180`
- Validade: 2026-12-04 a 2029-03-08
- CA: TRUE

Esse certificado fornece a identidade TLS para o endereço IP do servidor; não exige registrar domínio.

## Alterações feitas no cliente nativo

Na branch `build/lightpanda-session-token`:

1. URL da API fixada em `https://137.131.202.180:3461`; instalações atualizadas também sobrescrevem uma URL antiga salva.
2. Certificado público incluído em `app/src/main/res/raw/infoand_browser_cert.pem` e usado como trust anchor dedicado nas conexões HTTPS. A validação padrão do IP permanece ativa; não foi instalado um trust-all nem desativada a verificação TLS.
3. Configurações pedem somente o token de sessão Bearer; não há login, senha, cadastro ou campo de domínio.
4. Menu ⋮ ampliado com voltar, avançar, recarregar página, atualizar captura e testar conexão, mantendo início, atalhos, favoritos, histórico, modo privado, limpeza local e configurações.
5. Versão Android incrementada para 1.0.2 / versionCode 3.

## Limite de validação

O teste externo a `137.131.202.180:3461/health` a partir do computador Windows terminou em timeout. Logo, a correção do APK e o certificado foram aplicados no código, mas a conectividade pública da API ainda não está comprovada. A porta interna 3460 e o CDP 9222 devem continuar restritos a loopback; é necessário confirmar no servidor `infoand-vnic` se o serviço HTTPS está ouvindo em 3461 e se a regra de firewall/NSG permite essa porta.
