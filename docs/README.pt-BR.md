<p align="center"><a href="../README.md">简体中文</a> &nbsp;·&nbsp; <a href="README.en.md">English</a> &nbsp;·&nbsp; <a href="README.zh-TW.md">繁體中文</a> &nbsp;·&nbsp; <a href="README.ja.md">日本語</a> &nbsp;·&nbsp; <a href="README.ko.md">한국어</a> &nbsp;·&nbsp; <a href="README.es.md">Español</a> &nbsp;·&nbsp; <strong>Português (BR)</strong> &nbsp;·&nbsp; <a href="README.ru.md">Русский</a></p>

<p align="center"><a href="screenshots/en/home.jpg"><img src="screenshots/en/home.jpg" width="100%" alt="Página inicial do TVAppStore: carrossel em destaque e prateleiras de apps"></a></p>

<p align="center">
  <a href="https://github.com/Gokotx/TVAppStore/releases/latest"><img src="https://img.shields.io/badge/versão-0.2.0-0969da?style=flat" alt="Versão 0.2.0"></a>
  <a href="https://github.com/Gokotx/TVAppStore/stargazers"><img src="https://img.shields.io/github/stars/Gokotx/TVAppStore?style=flat&amp;label=Stars&amp;color=bf8700&amp;cacheSeconds=3600" alt="GitHub Stars"></a>
  <a href="../LICENSE"><img src="https://img.shields.io/badge/License-MIT-0969da?style=flat" alt="Licença MIT"></a>
  <a href="../android-app/app/build.gradle.kts"><img src="https://img.shields.io/badge/Android-8.0%2B-087e9f?style=flat" alt="Compatível com Android 8.0+"></a>
</p>

<p align="center"><strong>TVAppStore é uma loja de código aberto para Android TV / Google TV.</strong><br>583 apps de TV de código aberto, navegação pensada para o controle remoto, catálogo offline e verificação após o download.</p>

<p align="center"><strong><a href="#download">Download</a></strong> &nbsp;·&nbsp; <a href="#features">Recursos</a> &nbsp;·&nbsp; <a href="#screenshots">Capturas</a> &nbsp;·&nbsp; <a href="#install-and-use">Instalação e uso</a> &nbsp;·&nbsp; <a href="#development">Desenvolvimento</a> &nbsp;·&nbsp; <a href="#project-layout">Estrutura</a></p>

<a name="download"></a>

## Download

Versão atual **TVAppStore 0.2.0** para **Android TV / Google TV (Android 8.0+, minSdk 26)**.

| Quero... | Comece aqui |
| :--- | :--- |
| Obter o APK para TV | [GitHub Releases](https://github.com/Gokotx/TVAppStore/releases/latest) (ainda não há lançamento oficial; quando houver, o app também o detecta em **Configurações → Verificar atualização**) |
| Compilar por conta própria | Veja [Desenvolvimento](#development): `gradle :app:assembleDebug` |
| Instalar na TV | [Instalação e uso](#install-and-use) · USB · ADB |
| Adicionar ou corrigir um app | [Dados do catálogo](#project-layout) · `catalog-builder/` · GitHub Issues |
| Ver o código e a licença | [android-app](../android-app) · [catalog-builder](../catalog-builder) · [MIT](../LICENSE) |

<a name="features"></a>

## Recursos

**Início (Descobrir)**: carrossel “Escolha do editor” (esquerda/direita para trocar) e prateleiras: Escolhas editoriais, Mais populares, Mídia e entretenimento, Launchers e ferramentas e Todos os apps, ordenadas por avaliação, atualidade e completude dos dados.

**Categorias**: 9 categorias, 583 apps — Ferramentas do sistema 126, Launchers 104, IPTV 103, Streaming 87, Central de mídia 66, Reprodutores de vídeo 42, Navegadores de TV 24, Gerenciadores de arquivos 21, Jogos 10.

**Busca**: chinês, inglês, pinyin, iniciais e nome do pacote; digite `tv` para encontrar apps relacionados a TV.

**Detalhes do app**: estrelas e downloads do GitHub, categoria, tamanho e versão do pacote, licença de código aberto, data da última atualização, várias capturas reais com lightbox em tela cheia (esquerda/direita no controle), descrição, QR do código-fonte e permissões solicitadas.

**Download e instalação**: seleção automática de espelhos na China continental, retomada HTTP Range; ao terminar, verifica tamanho e SHA-256 antes de entregar ao instalador do sistema, com dicas específicas para firmware Huawei (Pure Mode), TCL, Skyworth e YunOS.

**Atualização do app**: verifica a versão do próprio TVAppStore no GitHub Releases, baixa, verifica e instala.

**Experiência na TV**: navegação completa com D-pad e memória de foco, cache local offline-first, interface em inglês e chinês simplificado (segue o idioma do sistema e pode ser alterada), pressione `MENU` / `M` para abrir as Configurações em qualquer tela.

<a name="screenshots"></a>

## Capturas

<p align="center">
  <a href="screenshots/en/home.jpg"><img src="screenshots/en/home.jpg" width="49%" alt="Início"></a>
  <a href="screenshots/en/categories.jpg"><img src="screenshots/en/categories.jpg" width="49%" alt="Categorias"></a>
</p>
<p align="center"><sub>Descobrir: escolha do editor e prateleiras</sub> &nbsp;&nbsp;&nbsp; <sub>Categorias: filtrar por categoria</sub></p>

<p align="center">
  <a href="screenshots/en/search.jpg"><img src="screenshots/en/search.jpg" width="49%" alt="Busca"></a>
  <a href="screenshots/en/detail-top.jpg"><img src="screenshots/en/detail-top.jpg" width="49%" alt="Detalhes do app"></a>
</p>
<p align="center"><sub>Busca: chinês / inglês / pinyin / iniciais / pacote</sub> &nbsp;&nbsp;&nbsp; <sub>Detalhes: estrelas, downloads, licença e atualização</sub></p>

<p align="center">
  <a href="screenshots/en/detail-preview.jpg"><img src="screenshots/en/detail-preview.jpg" width="49%" alt="Prévias, descrição e permissões"></a>
  <a href="screenshots/en/lightbox.jpg"><img src="screenshots/en/lightbox.jpg" width="49%" alt="Lightbox de capturas"></a>
</p>
<p align="center"><sub>Prévias, descrição e permissões solicitadas</sub> &nbsp;&nbsp;&nbsp; <sub>Lightbox: esquerda/direita no controle</sub></p>

<p align="center">
  <a href="screenshots/en/settings.jpg"><img src="screenshots/en/settings.jpg" width="49%" alt="Configurações"></a>
  <a href="screenshots/en/update.jpg"><img src="screenshots/en/update.jpg" width="49%" alt="Atualização de software"></a>
</p>
<p align="center"><sub>Configurações: idioma e versão</sub> &nbsp;&nbsp;&nbsp; <sub>Atualização: verifica o GitHub Releases</sub></p>

[Capturas em chinês simplificado](../README.md#截图) · [Capturas em japonês](README.ja.md#スクリーンショット)

> A interface do app hoje só está em **English** e **简体中文**; as capturas são da interface em inglês.

<a name="install-and-use"></a>

## Instalação e uso

<details>
<summary>Instalar a partir de um USB</summary>

Copie o APK compilado (ou o baixado do Releases) para um pendrive, conecte à TV, abra com o gerenciador de arquivos da TV e permita a instalação quando solicitado. Depois o app aparece na lista de aplicativos.
</details>

<details>
<summary>Instalar via ADB</summary>

Ative o modo desenvolvedor e a depuração USB na TV e execute no computador:

```bash
adb connect <IP da TV>:5555
adb install -r TVAppStore.apk
adb shell monkey -p com.tvappstore.tv -c android.intent.category.LEANBACK_LAUNCHER 1
```

O script `scripts/start-tv-emulator.ps1` do repositório sobe um emulador Android TV e instala a build de depuração para testar primeiro no computador.
</details>

<details>
<summary>Aviso de “fontes desconhecidas” na primeira instalação</summary>

O TVAppStore instala pelo instalador do sistema, que precisa de permissão para fontes desconhecidas. Siga o aviso para permitir “instalar apps desconhecidos” ao TVAppStore e volte; a instalação continua. Em Huawei/Honor (Pure Mode, proteção aprimorada), TCL/FFALCON, Skyworth/Coocaa e YunOS, o app mostra dicas específicas de desbloqueio.
</details>

<details>
<summary>Por que demora um pouco na China continental?</summary>

GitHub e F-Droid costumam ser limitados ou inacessíveis lá. O TVAppStore testa espelhos disponíveis em segundo plano na inicialização, prioriza o mais rápido para ícones e capturas, e os downloads de APK usam espelhos com retomada. A largura de banda dos espelhos é limitada, então as primeiras prévias da página de detalhes podem levar alguns segundos.
</details>

<details>
<summary>Os downloads são seguros? Há verificação?</summary>

Após o download, o tamanho e o SHA-256 (quando o catálogo fornece) são verificados, e um pacote que falha nunca é instalado. Só entram apps de código aberto; nos detalhes você vê a fonte (GitHub / F-Droid), a licença e um QR para o repositório.
</details>

<details>
<summary>Trocar o idioma ou verificar atualização</summary>

Pressione `MENU` no controle (ou `M` no teclado) em qualquer tela para abrir Configurações: a interface está em English e 简体中文 e segue o idioma do sistema por padrão. “Verificar atualização” consulta o GitHub Releases.
</details>

<details>
<summary>A lista de apps funciona offline?</summary>

Na primeira inicialização, o catálogo incluído no APK é importado para o banco local. Depois, navegar, buscar e ver detalhes funcionam sem rede; só ícones, capturas e APK precisam de conexão.
</details>

<a name="development"></a>

## Desenvolvimento

**Gerador de catálogo (Python 3.12+)**: descoberta, triagem, análise de metadados e APK, deduplicação, verificação e geração de catálogo normalizado.

```powershell
cd catalog-builder
pip install -r requirements.txt
python main.py init-db
python main.py run            # pipeline completo: discover -> analyze -> verify -> collect-assets -> build
python -m unittest discover -s tests -v
```

**App para TV (Kotlin + Jetpack Compose for TV)**:

```powershell
cd android-app
gradle :app:testDebugUnitTest :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Exige JDK 17, Android SDK 35 e Gradle 8.11. O CI fica em [.github/workflows](../.github/workflows): `build-and-publish.yml` roda testes unitários e valida o esquema; `discover-incremental.yml` descobre apps novos de forma incremental.

Mais documentação: [Arquitetura e fluxo de dados](ARCHITECTURE.md) · [Mapeamento Python ↔ Schema ↔ Kotlin](DATA_MODEL_MAPPING.md) · [ADR 001](ADR/001-core-architecture.md)

<a name="project-layout"></a>

## Estrutura do projeto

O TVAppStore tem duas partes independentes e complementares:

- **`catalog-builder/`** (Python 3.12+): descoberta automática, triagem, análise de metadados e APK, pontuação de compatibilidade com TV, deduplicação, revisão manual, geração de catálogo normalizado, validação de esquema e assinatura.
- **`android-app/`** (Kotlin + Jetpack Compose for TV): cliente de loja local-first, cache-first, tolerante a offline e pensado para D-pad.

```text
TVAppStore/
├── android-app/              # Cliente Android TV (Kotlin + Compose for TV)
├── catalog-builder/          # Motor de descoberta e gerador de catálogo em Python
│   ├── discovery/            # Adaptadores de fontes (GitHub / F-Droid / ...)
│   ├── analyzer/             # Triagem, análise de APK/manifest/hardware e compatibilidade TV
│   ├── metadata/             # Parse de README/releases, coleta de imagens e classificadores
│   ├── scoring/              # Motor de pontuação de compatibilidade TV
│   ├── deduplication/        # Deduplicação entre fontes
│   ├── verification/         # Verificação de APK e confiabilidade da fonte
│   ├── storage/              # Banco SQLite e migrações
│   ├── generator/            # Geração, validação e otimização de assets
│   ├── config/               # Config: keywords / categories / sources / scoring
│   └── tests/                # Testes unitários e de contrato
├── schema/
│   └── catalog.schema.json   # Único contrato de catálogo compartilhado por Python e Kotlin
├── docs/                     # Arquitetura, mapeamento de campos, ADRs e READMEs localizados
├── scripts/                  # Scripts locais como o lançador de emulador
└── .github/workflows/        # CI de build do catálogo e descoberta incremental
```

Catálogo atual: 583 apps (GitHub 567, F-Droid 22), 2.250 capturas, 732.734 estrelas e 35.623.152 downloads no total.

<a name="license"></a>

## Licença e créditos

Este projeto é distribuído sob a [licença MIT](../LICENSE). Todos os apps do catálogo são projetos de código aberto; direitos e licenças pertencem aos respectivos autores. O TVAppStore apenas os descobre, organiza e instala, sem modificar o conteúdo. Obrigado pelo trabalho de código aberto de [Jellyfin](https://github.com/jellyfin/jellyfin-androidtv), [SmartTube](https://github.com/yuliskov/SmartTube), [Moonlight](https://github.com/moonlight-stream), [HaloTV](https://github.com/Null9797/halo-tv) e outros, e ao F-Droid pelos metadados.

Feedback e issues: [GitHub Issues](https://github.com/Gokotx/TVAppStore/issues)