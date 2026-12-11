# Cuttie — app nativo (Android)

App de cartões post-it para guardar frases e palavras em qualquer idioma, com tradução
automática no próprio aparelho e pronúncia pela voz do Android.

Esta é a versão **100% nativa** (Kotlin + Jetpack Compose), sem navegador e sem WebView.

## O que já funciona

- **Frases** e **Palavras** em duas abas, com contador.
- Cartões agrupados por idioma, **uma cor diferente para cada idioma** (12 tons pastel).
- **Tradução automática** com ML Kit no aparelho: detecta o idioma e traduz para o idioma
  escolhido. O modelo é baixado uma vez e depois funciona **offline**.
- **🔊 Pronúncia** com `TextToSpeech` no idioma original, 3 velocidades e timbre
  automático / feminino / masculino.
- Tema **claro / escuro / sistema**, cartões **compactos** (2 por linha).
- Interface em **6 idiomas** (pt, en, es, fr, it, de) e escolha do **idioma da tradução**.
- **Exportar / importar** JSON compatível com o backup do app web.
- Dados guardados no próprio aparelho (`filesDir/cards.json` e `prefs.json`).

## O que ainda NÃO está aqui

- Login Google e sincronização com o Firestore (o app web continua sendo o que sincroniza).
  É o próximo bloco depois que esta versão compilar e rodar.

## Estrutura

```
app/src/main/java/app/cuttiebook/
  Data.kt         modelo do cartão, preferências e armazenamento em JSON
  I18n.kt         textos da interface em 6 idiomas + bandeiras + nomes de idiomas
  Services.kt     tradução (ML Kit) e voz (TextToSpeech)
  Theme.kt        paletas clara/escura e as 12 cores dos post-its
  MainActivity.kt entrada do app
  Ui.kt           estado do app e todas as telas (Compose)
app/src/main/res/  ícone, tema e nome do app
.github/workflows/build.yml  compila o APK no GitHub, de graça
```

## Como gerar o APK

### Opção 1 — GitHub (não instala nada no PC)

1. Crie um repositório novo e vazio no GitHub (pode ser privado).
2. Suba o conteúdo desta pasta (arraste as pastas para a página do repositório).
3. Abra a aba **Actions** → o trabalho "Gerar APK do Cuttie" roda sozinho em ~5 minutos.
4. Clique na execução → em **Artifacts** baixe **Cuttie-APK** (um .zip com o APK dentro).

### Opção 2 — Android Studio

1. Instale o Android Studio e abra esta pasta (**File → Open**).
2. Aceite o "Sync" (ele baixa o Gradle e as dependências).
3. **Build → Build Bundle(s)/APK(s) → Build APK(s)**.
4. O APK fica em `app/build/outputs/apk/debug/app-debug.apk`.

## Detalhes técnicos

- `compileSdk 34`, `minSdk 26`, `targetSdk 34`, Kotlin 1.9.24, AGP 8.5.2, Compose BOM 2024.06.00.
- `applicationId = app.cuttiebook.native` — **de propósito**, para instalar **ao lado** do app
  antigo (`app.cuttiebook`, que é o TWA do site) sem dar conflito de assinatura.
- APK de debug já vem assinado com a chave de debug, então instala direto no celular.
