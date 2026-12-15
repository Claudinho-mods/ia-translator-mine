# AI Item Translator 2.0.1 — GitHub build

Este pacote contém o código-fonte do mod e um workflow do GitHub Actions preparado para compilar um JAR novo com Java 25.

## O que muda nesta compilação

- Versão do mod elevada para **2.0.1**, para distingui-la do JAR antigo 1.0.0 e do pacote-fonte 2.0.0.
- O workflow compila o projeto com Gradle e verifica que o arquivo `fabric.mod.json` dentro do JAR informa `2.0.1`.
- O JAR é copiado com um nome exclusivo por execução: `AI-Item-Translator-2.0.1-GitHub-build-N.jar`.
- O artefato no GitHub tem nome exclusivo por execução: `AI-Item-Translator-2.0.1-BUILD-N`.
- O workflow não usa `archive: false`, portanto o nome personalizado do artefato não é descartado.

## Como atualizar o repositório

1. Extraia este ZIP.
2. Abra seu repositório GitHub e envie **o conteúdo desta pasta diretamente para a raiz** do repositório, substituindo os arquivos antigos. Não envie a pasta externa como subpasta.
3. Confirme que estes caminhos aparecem na raiz do repositório:
   - `.github/workflows/build.yml`
   - `build.gradle`
   - `gradle.properties`
   - `src/main/java/...`
4. Faça commit na branch `main` ou `master`.
5. Abra **Actions** e selecione `Build AI Item Translator 2.0.1`.
6. Abra a execução mais recente, identificada como `AI Item Translator 2.0.1 — build #N`.
7. Só baixe quando a execução terminar com **Success**. Na seção **Artifacts**, escolha `AI-Item-Translator-2.0.1-BUILD-N`.
8. Extraia o ZIP do artefato. Dentro estará o JAR com nome `AI-Item-Translator-2.0.1-GitHub-build-N.jar` e seu arquivo `.sha256`.

**Importante:** os artefatos das execuções antigas continuam aparecendo no histórico do GitHub. Escolha sempre a execução mais recente e confirme que tanto o nome da execução quanto o artefato contêm `2.0.1`. O JAR interno também é validado pelo workflow para conter `"version": "2.0.1"`.

## Requisitos do projeto

- JDK 25
- Gradle 9.6.0 (instalado automaticamente pelo workflow)
- Minecraft 26.3 / Fabric conforme declarado no `gradle.properties` e `fabric.mod.json`

O JAR só será gerado após uma execução bem-sucedida no GitHub Actions. Este pacote contém o fonte e a automação, não um binário previamente compilado.
