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
