# AI Item Translator (Fabric, Minecraft Java 26.3)

Mod **client-side** que detecta textos de mods (itens, blocos, entidades, efeitos, encantamentos...)
que não têm tradução no idioma do jogo e os traduz com IA em segundo plano.

## Compilar
Requisitos: JDK 25 e Gradle 9.6.0.
    gradle wrapper --gradle-version 9.6.0    (uma vez)
    ./gradlew build
O jar sai em `build/libs/ai-item-translator-1.0.0.jar`.
Confira versões de Loom / Fabric API em https://fabricmc.net/develop e ajuste `gradle.properties`.

## Configurar (config/ai-translator.json, criado no primeiro início)
- `provider`: "anthropic" (padrão, modelo claude-haiku-5-5) ou "openai" (qualquer API compatível; exige `model`)
- `apiKey`: sua chave (ou variável de ambiente AI_TRANSLATOR_API_KEY)
- `targetLanguage`: "auto" (idioma do jogo) ou ex.: "pt_br"
- `keyPrefixes`: quais chaves traduzir; ["*"] traduz tudo
- `maxKeysPerRun`, `batchSize`, `ignoredMods`

Exemplo Ollama local: provider "openai", baseUrl "http://localhost:11434/v1", model "qwen2.5:7b".

## Como funciona
1. Lê `assets/*/lang/en_us.json` de cada mod e compara com `<idioma>.json`.
2. Envia as chaves faltantes em lotes para a IA, preservando %s e códigos §.
3. Guarda em `config/ai-translator/cache_<idioma>.json` (só traduz de novo se o texto original mudar).
4. Um wrapper de `Language` mostra a tradução; resource packs que já traduzem têm prioridade.

## Compilar sem instalar nada (GitHub Actions)
1. Crie um repositório no GitHub e envie estes arquivos (incluindo a pasta `.github`).
2. Abra a aba **Actions**, aguarde o workflow `build` terminar.
3. Baixe o artefato `ai-item-translator` (contém o .jar). Use o jar sem `-sources`.
