# Android Mods Manager

[日本語](../README.md) · [English](../README.en.md) · [한국어](README.ko.md) · [简体中文](README.zh-CN.md) · [繁體中文](README.zh-TW.md) · [Русский](README.ru.md) · Português (Brasil) · [Bahasa Indonesia](README.id.md) · [Türkçe](README.tr.md) · [Español](README.es.md)

O Android Mods Manager permite pesquisar, instalar e atualizar os aplicativos do Android Mods Tools em uma única tela.

- **Requisitos** — Somente Android 15 (API 35) ou superior em ARM64 (`arm64-v8a`). Não é necessário root nem Vector para o uso normal.
- **Download** — Obtenha o APK em [GitHub Releases](https://github.com/Android-Mods-Tools/AndroidModsManager/releases).

## Catálogo público

Você pode atualizar o [catálogo público](../catalog/apps.json) enquanto o app está em execução. O APK inclui uma cópia gerada a partir do mesmo arquivo no momento do build, permitindo navegar pela lista de apps mesmo offline.

O catálogo lista atualmente nove aplicativos:

- Android Mods Manager
- Dark App Tools
- Package Installer Compatibility
- Tail ADB
- Legacy Game Tools
- Rain Compatibility Tools
- Profile Tools
- Speaker Sound Tools
- App Isolation Tools

## Principais recursos

- **Pesquisa** — Pesquise por nome do app, descrição ou nome do pacote e filtre por status de instalação (instalados ou não instalados).
- **Verificação de versões** — Verifica lançamentos públicos do GitHub em paralelo: até 4 por vez sem autenticação ou até 6 usando um token de acesso pessoal do GitHub (opcional). Usa ETags para verificar alterações, reutiliza os dados em cache em respostas HTTP 304 e ajusta o intervalo de novas tentativas conforme os limites de requisição.
- **Atualizações** — Na aba **Atualizações**, baixe atualizações em lote e instale os APKs preparados em sequência. Use **Incluir versões de prévia** em **Configurações** para decidir se pré-lançamentos entram como candidatos à atualização.
- **Verificação de APK** — Antes da instalação, verifica o nome do pacote, o certificado de assinatura, o hash SHA-256, a versão e a compatibilidade do APK baixado com a versão do Android do dispositivo (`minSdk`). APKs depuráveis (`debuggable`) e exclusivos para teste (`test-only`) são rejeitados.
- **Migração** — Para apps suportados que mudaram o nome do pacote, a tela de detalhes do app exibe instruções de migração quando o pacote anterior é detectado.
- **Aparência e idioma** — A interface em Material 3 oferece temas claro e escuro e permite alternar entre todos os 10 idiomas suportados.
- **Licenças** — Em **Configurações → Licenças**, pesquise a lista de componentes e abra qualquer item para consultar o texto da licença e os avisos de direitos autorais.

## Escolha do instalador

Em **Configurações → Instalador**, escolha o instalador padrão do Android, Shizuku, root, Sui ou um instalador de APK de terceiros. Para instaladores de terceiros, é possível definir um aplicativo específico ou escolher um a cada instalação.

- Shizuku e Sui só aparecem como opções quando detectados. Se o instalador selecionado deixar de ser detectado, ele continua listado como “indisponível”.
- Ao selecionar root, Shizuku ou Sui, o gerenciador verifica as permissões imediatamente e só salva a opção se o acesso for concedido.

## Idiomas suportados

O aplicativo oferece suporte a 10 idiomas:

- English / 日本語 / 한국어 / 简体中文 / 繁體中文 / Русский / Português (Brasil) / Bahasa Indonesia / Türkçe / Español

Você pode alterar o idioma de exibição tanto pelo seletor interno do aplicativo (idioma do sistema mais os 10 idiomas) quanto pelas configurações de idioma por aplicativo do Android 13+ (`locales_config.xml`).

## Builds de lançamento

Os builds de lançamento usam R8 para otimizar o código (`minifyEnabled`) e remover recursos não utilizados (`shrinkResources`). Para manter o APK enxuto, o build tem como alvo apenas a ABI `arm64-v8a`, mantém somente os recursos dos 10 idiomas suportados e exclui informações de build e metadados desnecessários de bibliotecas.

[Instruções de build e assinatura](releasing.md) · [MIT License](../LICENSE)

## Apoie o desenvolvimento

Se este projeto é útil para você, considere apoiar meu trabalho pelo [GitHub Sponsors](https://github.com/sponsors/ryuya0124).

[![Apoie o desenvolvimento](https://img.shields.io/badge/Sponsor-EA4AAA?style=for-the-badge&logo=githubsponsors&logoColor=white)](https://github.com/sponsors/ryuya0124)
