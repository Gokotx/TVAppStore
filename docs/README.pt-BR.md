<p align="center"><a href="../README.md">简体中文</a> &nbsp;·&nbsp; <a href="README.en.md">English</a> &nbsp;·&nbsp; <a href="README.zh-TW.md">繁體中文</a> &nbsp;·&nbsp; <a href="README.ja.md">日本語</a> &nbsp;·&nbsp; <a href="README.ko.md">한국어</a> &nbsp;·&nbsp; <a href="README.es.md">Español</a> &nbsp;·&nbsp; <strong>Português (BR)</strong> &nbsp;·&nbsp; <a href="README.ru.md">Русский</a></p>

<p align="center"><a href="screenshots/en/home.jpg"><img src="screenshots/en/home.jpg" width="100%" alt="Página inicial do TVAppStore: carrossel em destaque e prateleiras de apps"></a></p>

<p align="center">
  <a href="https://github.com/Gokotx/TVAppStore/releases/latest"><img src="https://img.shields.io/badge/versão-0.2.1-0969da?style=flat" alt="Versão 0.2.1"></a>
  <a href="https://github.com/Gokotx/TVAppStore/stargazers"><img src="https://img.shields.io/github/stars/Gokotx/TVAppStore?style=flat&amp;label=Stars&amp;color=bf8700&amp;cacheSeconds=3600" alt="GitHub Stars"></a>
  <a href="../LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-0969da?style=flat" alt="Licença GPL-3.0"></a>
  <a href="../android-app/app/build.gradle.kts"><img src="https://img.shields.io/badge/Android-8.0%2B-087e9f?style=flat" alt="Compatível com Android 8.0+"></a>
</p>

<p align="center"><strong>TVAppStore é uma loja de código aberto para Android TV / Google TV.</strong><br>Coleta automaticamente apps de código aberto do GitHub adaptados para TV, para baixar e usar direto na sua TV: navegação pensada para o controle remoto, catálogo offline e verificação após o download.</p>

<p align="center"><strong><a href="#download">Download</a></strong> &nbsp;·&nbsp; <a href="#features">Recursos</a> &nbsp;·&nbsp; <a href="#screenshots">Capturas</a> &nbsp;·&nbsp; <a href="#install-and-use">Instalação e uso</a> &nbsp;·&nbsp; <a href="#development">Desenvolvimento</a></p>

> **Aviso legal**: O código deste projeto é licenciado sob [GPL-3.0](../LICENSE). Os apps de terceiros exibidos ou baixados por meio deste projeto pertencem aos seus respectivos autores; este projeto apenas fornece um índice. Exclua qualquer app baixado por meio deste projeto em até 24 horas.

<a name="download"></a>

## Download

Compatível com **Android TV / Google TV (Android 8.0+)**.

| Quero... | Comece aqui |
| :--- | :--- |
| Obter o APK para TV | [GitHub Releases](https://github.com/Gokotx/TVAppStore/releases/latest) (o app verifica novas versões em **Configurações → Verificar atualização**) |
| Compilar por conta própria | Veja [Desenvolvimento](#development): `gradle :app:assembleDebug` |
| Instalar na TV | [Instalação e uso](#install-and-use) · USB · ADB |
| Adicionar ou corrigir um app | [Inclua seu app e guia de informações](#submit) · GitHub Issues |
| Ver o código e a licença | [android-app](../android-app) · [catalog-builder](../catalog-builder) · [GPL-3.0](../LICENSE) |

<a name="features"></a>

## Recursos

**Início (Descobrir)**: carrossel “Escolha do editor” (esquerda/direita para trocar) e prateleiras: Escolhas editoriais, Mais populares, Mídia e entretenimento, Launchers e ferramentas e Todos os apps, ordenadas por avaliação, atualidade e completude dos dados.

**Categorias**: navegue por apps por categoria — Ferramentas do sistema, Launchers, IPTV, Streaming, Central de mídia, Reprodutores de vídeo, Navegadores de TV, Gerenciadores de arquivos e Jogos.

**Busca**: chinês, inglês, pinyin, iniciais e nome do pacote; digite `tv` para encontrar apps relacionados a TV. A tela de busca inclui um teclado alfabético no estilo Apple TV com fallback de pinyin.

**Detalhes do app**: estrelas e downloads do GitHub, categoria, tamanho e versão do pacote, licença de código aberto, data da última atualização, várias capturas reais com lightbox em tela cheia (esquerda/direita no controle), descrição, QR do código-fonte e permissões solicitadas.

**Instalados**: uma nova aba Instalados lista os apps do aparelho com ações de abrir, desinstalar e atualizar; atualiza automaticamente ao entrar, filtra entradas do sistema como as configurações do sistema e mantém um cache local. Apps instalados por «Instalar por QR» registram a página de origem, URL do APK, versão e assinatura, e a página original é analisada novamente em segundo plano para buscar atualizações.

**Instalar por QR**: toque em «Instalar por QR» nas Configurações para exibir um QR da rede local e a página H5 de envio; após escanear com o celular, confirme na página o link de APK detectado automaticamente ou um pacote candidato para enviar à TV. É possível tentar de novo após cancelar, e a página H5 usa modais no estilo Apple com zoom e rolagem horizontal bloqueados.

**Download e instalação**: seleção automática de espelhos na China continental, retomada HTTP Range; ao terminar, verifica tamanho e SHA-256 antes de entregar ao instalador do sistema, com dicas específicas para firmware Huawei (Pure Mode), TCL, Skyworth e YunOS. O resultado da instalação é verificado de forma rigorosa: instalações canceladas ou interrompidas pelo instalador do fabricante nunca são reportadas como sucesso, e a reinstalação da mesma versão é suportada; APKs baixados ou enviados pelo app são limpos automaticamente após o uso ou cancelamento.

**Atualização do app**: verifica a versão do próprio TVAppStore no GitHub Releases, baixa, verifica e instala; apps instalados por links enviados também verificam novas versões em segundo plano na aba Instalados.

**Experiência na TV**: navegação completa com D-pad e memória de foco, cache local offline-first, interface em inglês e chinês simplificado (segue o idioma do sistema e pode ser alterada), abra as Configurações a qualquer momento com `MENU` / `M` ou o botão de configurações no canto superior direito de cada aba, com aparência Escuro / Claro / Automático.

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

<p align="center">
  <a href="screenshots/en/scan-install.jpg"><img src="screenshots/en/scan-install.jpg" width="49%" alt="Instalar por QR"></a>
  <a href="screenshots/en/scan-install-phone.jpg"><img src="screenshots/en/scan-install-phone.jpg" width="49%" alt="Página de instalação por QR no celular"></a>
</p>
<p align="center"><sub>Instalar por QR: QR code da rede local na TV</sub> &nbsp;&nbsp;&nbsp; <sub>H5 no celular: envie um APK ou cole um link, escolha o pacote e envie para a TV</sub></p>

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

Após o download, o tamanho e o SHA-256 (quando o catálogo fornece) são verificados, e um pacote que falha nunca é instalado. Entram apps de código aberto e apps oficiais cujo fabricante publica uma versão de Android TV no site oficial; nos detalhes você vê a fonte (GitHub / F-Droid / Site oficial), a licença e um QR para a fonte.
</details>

<details>
<summary>Trocar o idioma ou verificar atualização</summary>

Pressione `MENU` no controle (ou `M` no teclado) ou toque no botão de configurações no canto superior direito de cada aba para abrir Configurações: a interface está em English e 简体中文 e segue o idioma do sistema por padrão; a aparência pode ser Escuro, Claro ou Automático; “Verificar atualização” consulta o GitHub Releases.
</details>

<details>
<summary>Como instalo apps na TV escaneando um QR com o celular?</summary>

Mantenha a TV e o celular na mesma rede local, abra Configurações → «Instalar por QR» no canto superior direito e escaneie o QR da TV com o celular para abrir a página H5 de envio. A página detecta o APK no link atual ou lista pacotes candidatos; confirme para enviar à TV e instalar. Você pode tentar novamente após cancelar ou falhar, e os envios ficam na aba Instalados.
</details>

<details>
<summary>Como gerencio os apps instalados e para onde vai o APK baixado?</summary>

A aba Instalados atualiza automaticamente ao entrar, permite abrir, desinstalar e avisar sobre atualizações, e filtra entradas do sistema como as configurações; apps instalados por envio de QR guardam a página de origem e verificam novas versões em segundo plano. APKs baixados ou enviados pelo app são excluídos automaticamente após a instalação ou quando o usuário cancela, sem deixar arquivos no cache interno nem em Downloads.
</details>

<details>
<summary>A lista de apps funciona offline?</summary>

Na primeira inicialização, o catálogo incluído no APK é importado para o banco local. Depois, navegar, buscar e ver detalhes funcionam sem rede; só ícones, capturas e APK precisam de conexão.
</details>

<a name="submit"></a>

## Inclua seu app e guia de informações

O TVAppStore lista apps Android públicos de código aberto e apps oficiais cujo fabricante publica uma versão de Android TV no site oficial; todos devem funcionar realmente no Android TV / Google TV. Além da descoberta automática, os autores podem pedir que o repositório seja rastreado.

### Apps oficiais de Android TV no site oficial

Alguns apps não estão nas lojas oficiais de TV, mas o fabricante distribui o APK de Android TV no site oficial. Eles são cadastrados em `catalog-builder/config/official_sites.yaml`: o build extrai os links APK reais da página oficial e verifica cada Manifest do APK com requisições HTTP Range.

- O nome do pacote deve coincidir com a configuração; o Manifest deve declarar `LEANBACK_LAUNCHER` e evidências de TV como `android.software.leanback`, tela sensível ao toque não obrigatória ou banner de Android TV;
- Versão, minSdk/targetSdk, ABIs, permissões e tamanho do arquivo vêm do APK real e das respostas HTTP, sem adivinhar nem inventar; o SHA-256 fica vazio se o site oficial não publicar um;
- APKs divididos por ABI ficam agrupados em uma mesma versão; downloads e outras estatísticas que o site não fornece ficam vazios em vez de zero;
- O catálogo apenas aponta para as URLs oficiais de download e nunca hospeda nem espelha APKs; se um pacote já estiver listado pelo GitHub / F-Droid, a entrada existente é mantida.

Os detalhes mostram a fonte como "Site oficial" para esses apps.

### Inclusão voluntária (GitHub Topic)

1. No seu repositório do GitHub, abra **About → Topics** e adicione `tvappstore` (você também pode adicionar tópicos de TV como `android-tv`, `leanback` ou `google-tv`).
2. Verifique se o repositório atende aos requisitos:
   - público, não arquivado e atualizado nos últimos 3 anos;
   - pelo menos 100 downloads no total (`downloads ≥ 100`) nos recursos APK dos seus GitHub Releases;
   - o `AndroidManifest.xml` do código ou o Manifest dentro de um APK de Release declara pelo menos uma marca de TV: entrada `LEANBACK_LAUNCHER`, `<uses-feature android:name="android.software.leanback" .../>` ou `android:banner`;
   - pelo menos um GitHub Release traz recursos `.apk` (não é preciso commitar APKs no código-fonte);
   - o repositório deve declarar uma licença de código aberto (LICENSE); o catálogo mostra a licença SPDX detectada pelo GitHub e exibe "não declarada" quando não houver reconhecimento.
3. O gerador do catálogo pesquisa `topic:tvappstore` com paginação completa, sem depender de palavras-chave ou posição na busca; todo repositório do GitHub precisa atender ao limite de downloads (total de downloads dos APKs nos seus GitHub Releases ≥ 100) para ser validado e incluído. Adicionar o tópico só coloca o repositório no início da fila de validação: nome do pacote, versão, permissões e suporte a TV ainda são verificados no Manifest / APK real, e repositórios sem APK utilizável ou sem evidência de TV não entram.

### Guia de informações

Tudo o que aparece na loja é lido automaticamente do repositório e dos Releases. Seguindo estas convenções você evita ícones ausentes, capturas vazias ou introdução em branco:

| Campo | Como é lido e o que fornecer |
| :--- | :--- |
| Nome do app | Vem do nome do repositório no GitHub (`-` e `_` viram espaços, máximo 48 caracteres); use um nome curto de app como nome do repositório |
| Frase curta | A Description do About do repositório, usada em listas e resultados de busca |
| Introdução | Os 3 primeiros parágrafos de texto simples do README (cerca de 520 caracteres). De preferência forneça chinês e inglês separados: `README.md` em inglês e `README.zh.md` / `README.zh-CN.md` / `README_zh.md` etc. em chinês (um README em chinês nunca é usado como inglês); `README_EN.md` / `README.en.md` também são lidos como fonte em inglês |
| Ícone | Recomendado: `fastlane/metadata/android/en-US/images/icon.png`; PNG/JPG/WebP chamados `icon` / `logo` / `ic_launcher` na árvore do repositório também valem. Deve ser quase quadrado (proporção 0.8–1.25, lado ≥ 96 px, 512×512 recomendado); o avatar do GitHub nunca é usado |
| Banner / hero | Recomendado: `fastlane/metadata/android/en-US/images/tvBanner.png`, `featureGraphic.png` (ou `tvBanner/1.png`, `featureGraphic/1.png` na mesma pasta); imagens citadas no README cujo nome contenha `banner` / `feature` / `cover` / `hero` / `header` / `backdrop` / `promo` / `poster` também valem. Horizontal, ≥ 480×240 e proporção ≥ 1.25, ideal 16:9 (1920×1080 ou 1280×720); se faltar, usa a primeira captura |
| Capturas de TV | Horizontais, ≥ 480×240 e proporção ≥ 1.05, no máximo 6 exibidas. Prioriza `fastlane/metadata/android/en-US/images/tvScreenshots/1.png`–`4.png` (`phoneScreenshots/1.png`–`4.png` como reserva), depois imagens do README (Markdown, HTML e caminhos relativos) e de pastas como `screenshots/`, `previews/`, `images/`, `docs/`, etc. Nomes com `tv` / `leanback` vêm primeiro e `phone` / `tablet` por último; selos, QR codes, SVG e links de vídeo são ignorados. Recomenda-se 16:9 |
| Categoria | Atribuída automaticamente pelo nome do repositório, Description, Topics e palavras-chave do README. Categorias disponíveis: `media-center`, `video-player`, `streaming`, `iptv`, `launcher`, `browser`, `file-manager`, `games`, `system-tools`. Descreva o tipo do app no About e adicione Topics relacionados |
| Versões e APK | Lidos dos GitHub Releases com recursos `.apk`, do mais novo ao mais antigo, mantendo até 10 versões; o nome da versão é a tag do Release. Para APKs separados por ABI inclua `arm64-v8a`, `armeabi-v7a`, `x86_64` ou `x86` no nome; use `universal` / `all` / `fat` para um APK universal |
| Data e downloads | A data de atualização é a publicação do Release mais recente com APK (ou o último push do repositório se não houver Release); os downloads são a soma das contagens dos recursos de Release registrados; se o recurso trouxer um digest SHA-256, o cliente verifica após baixar |
| Permissões e pacote | Os `uses-permission` e o nome do pacote são lidos do Manifest (incluindo módulos de dependência ou o Manifest dentro do APK); não precisa repetir no README |

<a name="development"></a>

## Desenvolvimento

**Gerador de catálogo (Python 3.12+)**: descoberta, triagem, análise de metadados e APK, deduplicação, verificação e geração de catálogo normalizado.

```powershell
cd catalog-builder
pip install -r requirements.txt
python main.py init-db
python main.py run            # pipeline completo: discover -> analyze -> verify -> collect-assets -> build
python official_discovery.py  # allowlisted official-site discovery report
python official_site_apps.py --discover --dry-run  # verify official TV entries (drop --dry-run to write)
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
