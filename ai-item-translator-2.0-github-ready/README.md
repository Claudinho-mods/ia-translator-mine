# AI Item Translator 2.0 — código-fonte

Projeto original preservado e ampliado para três provedores:

- `openai`: OpenAI e APIs compatíveis com OpenAI (OpenRouter, Groq, LM Studio etc.).
- `anthropic`: API Claude.
- `ollama`: Ollama local, sem chave de API.

## Requisitos para compilar

- Java JDK 25
- Gradle 9.6.0
- Minecraft 26.3 / Fabric Loader 0.19.5

Na pasta do projeto, execute:

```bash
gradle build
```

O JAR será criado em `build/libs/ai-item-translator-2.0.0.jar`.

## Configuração

Execute o jogo uma vez com o mod. Ele cria `config/ai-translator.json`.
Feche o jogo e edite o arquivo. Exemplos:

### OpenAI
```json
{
  "provider": "openai",
  "apiKey": "SUA_CHAVE",
  "baseUrl": "",
  "model": "gpt-4o-mini",
  "targetLanguage": "pt_br",
  "batchSize": 25,
  "maxKeysPerRun": 3000
}
```

### Anthropic
```json
{
  "provider": "anthropic",
  "apiKey": "SUA_CHAVE",
  "baseUrl": "",
  "model": "claude-3-5-haiku-latest",
  "targetLanguage": "pt_br"
}
```

### Ollama local
Instale e inicie o Ollama, baixe um modelo (por exemplo `ollama pull llama3.2`) e use:
```json
{
  "provider": "ollama",
  "apiKey": "",
  "baseUrl": "http://localhost:11434",
  "model": "llama3.2",
  "targetLanguage": "pt_br"
}
```

`targetLanguage: "auto"` usa o idioma selecionado no Minecraft. Se o idioma selecionado for inglês, o mod não traduz, pois não há necessidade. Para forçar português, use `pt_br`.

A chave também pode ser fornecida pela variável de ambiente `AI_TRANSLATOR_API_KEY`.
As traduções ficam em `.minecraft/config/ai-translator/`.

## Observações

- O mod é client-side.
- A tradução ocorre em segundo plano e requer conexão com o provedor escolhido (exceto a execução do Ollama, que requer o serviço local).
- Traduções são armazenadas em cache.
- O mod preserva placeholders e códigos de formatação; respostas com placeholders alterados são descartadas.
- A compilação ainda precisa ser executada em um ambiente JDK 25 + Gradle 9.6. Este ambiente de trabalho não dispõe dessas versões, então o JAR não foi compilado nem testado aqui.

## Compilar automaticamente pelo GitHub

O repositório já inclui `.github/workflows/build.yml`. Para gerar o JAR:

1. Crie um repositório no GitHub e envie **todo o conteúdo desta pasta**, incluindo a pasta oculta `.github`.
2. Faça um commit/push. O workflow também pode ser iniciado manualmente em **Actions → Build AI Item Translator → Run workflow**.
3. Abra a execução mais recente em **Actions**.
4. Na seção **Artifacts**, baixe `AI-Item-Translator-2.0.0`.
5. Extraia o arquivo baixado; dentro estará `ai-item-translator-2.0.0.jar`.

O workflow configura JDK 25 e Gradle 9.6.0, compila o projeto e publica o JAR como artefato por 14 dias. A primeira execução no GitHub ainda precisa confirmar que todas as dependências e versões declaradas no projeto estão disponíveis e são compatíveis.


## Atenção: onde baixar o JAR compilado

Este ZIP contém o **código-fonte**, não contém o JAR 2.0 já compilado. O arquivo novo só aparece depois que o GitHub Actions termina uma compilação com sucesso.

1. Extraia este ZIP.
2. No GitHub, abra o repositório e envie os **arquivos que estão dentro desta pasta** para a raiz do repositório. Não envie a pasta `ai-item-translator-2.0-source` como uma subpasta.
3. Confirme que o caminho no GitHub aparece exatamente como `.github/workflows/build.yml` (a pasta `.github` precisa estar na raiz, ao lado de `build.gradle` e `src`).
4. Faça commit na branch principal. O workflow inicia automaticamente. Também é possível abrir **Actions → Build AI Item Translator 2.0 → Run workflow**.
5. Abra a execução mais recente. Só baixe quando estiver com status verde **Success**. Na seção **Artifacts**, o arquivo aparece como `ai-item-translator-2.0.0.jar`.

Se estiver olhando a página **Releases**, é normal continuar vendo o JAR antigo: este workflow publica o JAR novo em **Actions → Artifacts**, não substitui automaticamente arquivos de uma release antiga.
