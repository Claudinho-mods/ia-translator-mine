# AI Item Translator — Fabric 26.3

Mod client-side para Minecraft Java 26.3 + Fabric. Ele detecta chaves de tradução ausentes de itens, blocos, grupos de itens e tooltips de mods, usa o texto `en_us`/`en_gb` do próprio mod como fonte e solicita a tradução para uma API de IA compatível com o formato OpenAI Chat Completions.

## O que faz

- Mantém intactas as traduções oficiais já disponíveis no idioma escolhido.
- Quando falta uma tradução, mostra o texto original em inglês enquanto a IA trabalha em segundo plano.
- Traduz em lotes, fora da thread de renderização.
- Salva as traduções em cache local para não pagar/solicitar a mesma tradução em cada inicialização.
- Lê os arquivos de idioma dentro dos mods carregados, incluindo mods empacotados como JAR.
- Comandos: `/ait scan` verifica os textos de itens/blocos dos mods; `/ait status` mostra o estado; `/ait reload` recarrega a configuração.

## Requisitos

- Minecraft Java **26.3**
- Fabric Loader **0.20.1 ou superior**
- Fabric API **0.169.4+26.3 ou compatível**
- Java **25**
- Uma chave de API de um serviço compatível com OpenAI Chat Completions (o padrão é a API da OpenAI).

> A assinatura do ChatGPT não inclui automaticamente créditos da API. O uso da API pode gerar cobrança separada. A chave fica apenas no arquivo de configuração local; não a compartilhe.

## Configuração

1. Compile e coloque `ai-item-translator-1.0.0.jar` em `.minecraft/mods`.
2. Inicie o jogo uma vez com Fabric. O mod criará `config/ai-item-translator/config.json`.
3. Feche o jogo e edite `config/ai-item-translator/config.json`.
4. Preencha `apiKey` com sua chave. O modelo padrão é `gpt-6.1-terra`; você pode trocar pelo modelo disponível na sua conta.
5. Abra o jogo novamente. O idioma-alvo padrão é Português do Brasil. O idioma selecionado nas opções do Minecraft também deve estar em Português (Brasil), código `pt_br`; para outro idioma, altere `targetLanguage` e `targetLocale` e reinicie o jogo.

Exemplo de configuração:

```json
{
  "enabled": true,
  "targetLanguage": "Português do Brasil (pt-BR)",
  "targetLocale": "pt_br",
  "apiBaseUrl": "https://api.openai.com/v1",
  "model": "gpt-6.1-terra",
  "apiKey": "COLOQUE_SUA_CHAVE_AQUI",
  "batchSize": 16
}
```

Também é possível definir a variável de ambiente `OPENAI_API_KEY`; ela tem prioridade sobre `apiKey` no arquivo.

Para usar outro provedor compatível com Chat Completions, troque `apiBaseUrl` e `model` conforme a documentação desse provedor. O endereço-base deve normalmente terminar em `/v1`, não em `/chat/completions`.

## Comandos

- `/ait scan` — percorre as chaves de itens/blocos encontradas nos arquivos ingleses. O mixin só enfileira as que estão sem tradução no idioma atual.
- `/ait status` — mostra quantidade em cache, textos-fonte, fila e estado da chave de API.
- `/ait reload` — relê o JSON de configuração.

## Compilar no Windows

Instale o **JDK 25** e o **Gradle 9.6**. Abra o terminal nesta pasta e execute:

```bat
gradle build
```

O JAR será criado em `build/libs/ai-item-translator-1.0.0.jar`.

Também é possível abrir a pasta como projeto Gradle no IntelliJ IDEA e executar a tarefa `build`.

## Limitações importantes

- O mod é apenas para o cliente; não precisa ser instalado no servidor.
- Só consegue usar texto-fonte existente nos arquivos `en_us.json` ou `en_gb.json` do mod. Mods que não fornecem nenhuma dessas fontes podem exibir a própria chave de tradução até que uma fonte seja adicionada.
- Textos criados diretamente como texto literal pelo código do mod, sem chave de localização, não são interceptados.
- Traduções oficiais existentes no idioma-alvo (presentes nos arquivos de idioma dos mods) não são substituídas. O mod só atua quando o idioma selecionado no Minecraft corresponde a `targetLocale`.
- A primeira compilação exige internet para o Gradle baixar Minecraft, Fabric Loom e as dependências.
