<h1 align="center">
  <img src="app/src/main/ic_launcher-playstore.png" alt="Ecos Logo" width="120">
  <br>
  Ecos - Fotografias físicas que ganham vida em Realidade Aumentada
</h1>

<p align="center">
  <img src="https://img.shields.io/badge/Kotlin-B125EA?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin">
  <img src="https://img.shields.io/badge/Android-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android">
  <img src="https://img.shields.io/badge/Jetpack_Compose-4285F4?style=for-the-badge&logo=android&logoColor=white" alt="Jetpack Compose">
  <img src="https://img.shields.io/badge/ARCore-0F9D58?style=for-the-badge&logo=google&logoColor=white" alt="ARCore">
  <img src="https://img.shields.io/badge/Firebase-FFCA28?style=for-the-badge&logo=firebase&logoColor=black" alt="Firebase">
</p>

## 📱 Sobre o Ecos
O **Ecos** é um aplicativo Android nativo desenvolvido em **Kotlin** e **Jetpack Compose** que transforma fotografias impressas comuns em **fotos vivas em Realidade Aumentada (AR)** utilizando **ARCore (SceneView / Filament)** e **Media3 (ExoPlayer)** — sem exigir impressoras proprietárias ou servidores pagos pesados. Ao apontar a câmera para uma foto impressa vinculada a um álbum, o vídeo correspondente ganha vida sobre a superfície física no espaço 3D, unindo memória tangível e experiência imersiva.

> **Status do projeto:** Fases 1 a 4 concluídas e validadas em dispositivo físico; Fase 5 finalizada com limpeza de código, suíte de testes unitários (`./gradlew testDebugUnitTest`), políticas TTL no Firestore e preparação para portfólio.

---

## 🚀 Download do Aplicativo

Experimente o **Ecos** em um dispositivo Android compatível com **Google Play Services for AR (ARCore)** e câmera:

<a href="https://github.com/CFSC3/Ecos/releases/download/v1/ecos.apk">
  <img src="https://img.shields.io/badge/BAIXE_O_APLICATIVO_CLICANDO_AQUI-FF9800?style=for-the-badge&logo=android&logoColor=white" alt="Download APK" />
</a>

**Como instalar e configurar:**
1. Baixe o arquivo `.apk` na página de *Releases* do repositório (`CFSC3/Ecos`) e abra-o no seu celular Android.
2. Caso o sistema solicite permissão, habilite a instalação de aplicativos de fontes confiáveis e toque em **Instalar**.
3. Para compilar o código-fonte localmente, adicione o arquivo `app/google-services.json` do seu projeto Firebase (com *Authentication*, *Cloud Firestore* e *Firebase Storage* ativos e o **SHA-1** cadastrado para Google Sign-In via *Credential Manager*).

---

## ✨ Principais Funcionalidades

- 🕶️ **Rastreamento AR em Tempo Real e Modo Mural (até 4 alvos):** Reconhecimento e pose 3D de fotos impressas filtradas pelo álbum ativo, com compilação assíncrona do `AugmentedImageDatabase` fora da *Main Thread*, correção de rotação do vídeo no plano 3D e espera do primeiro quadro (`onRenderedFirstFrame`) para evitar *flicker*.
- 🔊 **Foco de Áudio Inteligente:** Todas as fotos visíveis no Modo Mural reproduzem em sincronia, mantendo o áudio ativo apenas na foto mais próxima da câmera.
- 🎬 **Estúdio de Criação, Recorte e Transcodificação 720p:** Seleção ou captura de vídeo, recorte interativo (pinça e arraste), escolha de quadro na *timeline* com análise local de qualidade de rastreamento e padronização em **720p / 30 fps (H.264 / AAC)** via Media3 Transformer.
- 🖨️ **Exportação em PDF A4 a 300 DPI:** Formatos físicos padronizados (`10×15 cm`, `15×21 cm`, `20×25 cm` e `Polaroid` com janela interna `7,9×7,9 cm` e moldura clássica), suporte a Retrato e Paisagem nos formatos retangulares, estimativa de folhas, marcas de corte adaptativas e compartilhamento via `FileProvider` para impressão em **Tamanho Real (100%)**.
- 🎟️ **Modo Visitante Efêmero (QR Code e Código Curto):** Geração de passe temporário por álbum (validade de 3h) com QR Code via **ZXing**, leitura em tempo real com **CameraX + ML Kit Barcode Scanning**, entrada por código curto (`XXXX-XXXX`) com máscara visual e controle de cursor, troca rápida de cômodo reaproveitando a sessão anônima, validação cruzada nas *Security Rules* do Firestore/Storage, políticas **TTL** (`expiresAt`) e limpeza automática no *cold start*.
- ⚡ **Cache em Camadas e Identidade Aura Fria:** Pré-cache de vídeos com **Media3 `SimpleCache`** (`LRU` de 150 MB), cache local de imagens-gatilho (`EcosMediaCacheManager`) e interface em tema escuro/claro com a paleta exclusiva **Aura Fria**.

---

## 🛠️ Tecnologias e Arquitetura

O **Ecos** foi estruturado em **MVVM + Clean Architecture + Unidirectional Data Flow (UDF)**, separando camadas de apresentação, domínio, dados e motores nativos de mídia/AR:

- **Linguagem:** Kotlin 100% com Kotlin Coroutines e `StateFlow` / `Flow`
- **UI Toolkit:** Jetpack Compose + Material Design 3 (identidade visual *Aura Fria*)
- **Realidade Aumentada:** ARCore + SceneView / Filament (`AugmentedImageDatabase` e projeção 3D em `VideoProjectionPlane`)
- **Mídia e Cache:** Media3 (`ExoPlayer`, `Transformer` e `SimpleCache` LRU de 150 MB), extração de *frames* e análise de qualidade de alvo
- **Backend e Segurança:** Firebase Authentication (Google via Credential Manager + Anônimo), Cloud Firestore (com políticas TTL em `ecos_guestPasses` e `ecos_guestSessions`) e Firebase Storage (`/ecos/`)
- **Impressão e QR Code:** `PdfDocument` a 300 DPI + `FileProvider`, **ZXing** (geração de QR) e **CameraX + ML Kit Barcode Scanning** (leitura)
- **Testes Unitários:** JUnit 4 + `kotlinx-coroutines-test` (`./gradlew testDebugUnitTest`)


### Estrutura de Pacotes (`app/src/main/java/com/app/ecos`)

- `domain/model` & `domain/repository` — Modelos de domínio e contratos reativos (`Flow` / `StateFlow`).
- `data/remote` & `data/repository` — Integração com Firebase (Auth, Firestore, Storage), caminhos isolados (`EcosFirebasePaths`) e caches locais.
- `core/ar` — Montagem assíncrona do banco de imagens ARCore e projeção 3D (`VideoProjectionPlane`).
- `core/media` — Pool de reprodução multi-slot (`EcosExoPlayerController`), `SimpleCache`, extração de *frames*, análise de qualidade e transcodificação.
- `core/print` & `core/qr` — Geração de PDF A4, compartilhamento via `FileProvider`, *payload* e geração de QR Codes.
- `presentation/*` & `ui/theme` — Telas e *ViewModels* (`auth`, `guest`, `home`, `albums`, `ar`, `create`, `library`, `components`) e identidade visual *Aura Fria*.

---

## 🎥 Demonstração em Vídeo

> O GitHub não reproduz arquivos `.mp4` nativamente dentro de tabelas de imagem — use os links abaixo apontando para seus vídeos no repositório ou na *Release* (ou `.gif` caso prefira animação direta no Markdown).

- 🎬 **Tour Completo do Ecos (Criação, Impressão A4, AR e Visitante):** [Assistir vídeo de demonstração](https://github.com/CFSC3/Ecos/blob/main/videos/demo-ecos.mp4)
- 🕶️ **Modo Mural em AR + Foco de Áudio:** [Assistir vídeo do Modo Mural](https://github.com/CFSC3/Ecos/blob/main/videos/modo-mural.mp4)
- 🎟️ **Modo Visitante Efêmero (QR Code e Código Curto):** [Assistir vídeo do Modo Visitante](https://github.com/CFSC3/Ecos/blob/main/videos/modo-visitante.mp4)

---

## 🧪 Executando os Testes Unitários

A suíte de testes unitários roda na JVM sem depender de dispositivo físico ou Firebase real, cobrindo parsing e normalização de QR (`EcosQrPayloadTest`), regras de expiração e uso de passes/sessões (`GuestAccessModelsTest`), formatos físicos e empacotamento em folha A4 (`PrintFormatAndLayoutTest`), entrada/cooldown de visitante (`GuestJoinViewModelTest`) e limite de 4 slots + foco de áudio + ciclo de vida do scanner (`ArViewModelTest`):

    ```bash
    ./gradlew testDebugUnitTest

## 🗂️ Tour do Projeto e Portfólio

- **Fluxo de criação e impressão:** seleção/gravação de vídeo → recorte interativo → escolha de quadro e análise de qualidade → transcodificação **720p / 30 fps** → geração de **PDF A4 a 300 DPI** (`10×15 cm`, `15×21 cm`, `20×25 cm` e `Polaroid`).
- **Fluxo de experiência AR e compartilhamento:** carregamento do álbum ativo → compilação assíncrona do banco de imagens ARCore → detecção de até **4 fotos simultâneas** com áudio no alvo mais próximo → emissão de passe de visitante (3h) via QR Code ou código `XXXX-XXXX`.
- **Cuidados de impressão física:** prefira **papel fotográfico fosco (*matte*)**, evite vidro brilhante sobre a impressão e marque **Tamanho Real (100%)** desmarcando *"Ajustar à página"* para preservar as medidas em metros (`widthMeters` / `heightMeters`).
- **Segurança no versionamento:** credenciais locais (`app/google-services.json`, `local.properties`, `*.keystore` e `*.jks`) permanecem fora do Git pelo `.gitignore`.

---

## 👨‍💻 Autor
- **Carlos Felipe Souza Carvalho** — Desenvolvedor Android
