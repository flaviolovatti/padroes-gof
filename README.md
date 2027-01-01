# Caderno de Padrões GoF

Este é um dos cadernos de estudo da [Trilha dos cadernos](https://flaviolovatti.github.io/), que diz por onde começar e onde um continua o outro.

Os 23 padrões do GoF e dois da interface, em cinco níveis: criar, compor, decidir, conversar e percorrer, e a tela, em Java puro e sem dependências. Cada exemplo tem:

- uma **demo executável** (`XxxDemo.java`) que roda as alternativas lado a lado e **falha** se qualquer afirmação dela deixar de valer;
- uma **página em `docs/`** com simulador interativo, diagramas, limites da técnica, técnicas vizinhas e perguntas de entrevista.

As páginas trazem cópias dos trechos marcados com `// <region>` nos arquivos Java, e o `scripts/check_docs.py` confere que as cópias continuam iguais ao código. Não há JUnit: a própria demo é o teste.

## Os cinco níveis

Estude na ordem: cada nível usa o que o anterior construiu. O [índice](https://flaviolovatti.github.io/padroes-gof/) mostra o que você domina ao fim de cada nível e guarda, no seu navegador, quais exemplos você já estudou.

1. **Criar objetos**: quem cria o objeto decide muito: qual classe, com que partes, a partir de quê e quantas vezes. Os padrões criacionais tiram essa decisão de quem só quer usar.
2. **Compor objetos**: juntar objetos para somar comportamento sem herança: adaptar, embrulhar, tratar um e muitos igual, esconder um subsistema e compartilhar o que se repete.
3. **Decidir o comportamento**: trocar como uma decisão é tomada sem mexer em quem decide: algoritmo, estado, pedido, passos fixos, quem atende e como desfazer.
4. **Conversar e percorrer**: objetos que se avisam sem se conhecer e operações que percorrem estruturas sem que a estrutura saiba delas.
5. **A tela**: os padrões aplicados a uma interface com estado: separar o que decidir do que mostrar e fazer o estado só mudar por ações nomeadas.

Antes deste caderno, ajudam o [SRP](https://flaviolovatti.github.io/principios-e-idiomas/nivel-1/01-srp.html) e o [DIP](https://flaviolovatti.github.io/principios-e-idiomas/nivel-1/05-dip.html), os princípios que quase todo padrão aplica. Depois dele, vêm o [Service Layer](https://flaviolovatti.github.io/arquitetura-de-aplicacao/nivel-1/01-service-layer.html) e o [Ports & Adapters](https://flaviolovatti.github.io/arquitetura-de-aplicacao/nivel-3/07-ports-and-adapters.html), com os mesmos movimentos na escala da aplicação, e a [Specification](https://flaviolovatti.github.io/modelagem-de-dominio/nivel-2/05-specification.html), com o Composite e o Interpreter aplicados a regras de negócio.

## Como rodar

Requer JDK 25 ou mais recente. Não é preciso instalar o Maven: o wrapper (`./mvnw`) baixa a versão certa na primeira execução.

```bash
./mvnw -q compile exec:java                         # lista os exemplos
./mvnw -q compile exec:java -Dexec.args=3           # roda pelo número
./mvnw -q compile exec:java -Dexec.args=mvvm        # ou pelo id
```

Ou gere o jar uma vez e rode direto:

```bash
./mvnw -q package
java -jar target/padroes-gof-1.0-SNAPSHOT.jar store-reducer
```

Na IDE, abra a pasta como projeto Maven (pelo `pom.xml`) e rode o `main` de qualquer `XxxDemo`. A saída das demos é em UTF-8; se os acentos saírem quebrados no terminal, rode com `-Dstdout.encoding=UTF-8`.

## Conferindo as páginas

As páginas são HTML estático, e os trechos de código e as saídas que elas mostram são cópias. Um script confere que elas continuam em dia com o código e entre si (Launcher, navegação, índice, README, links, regiões de código e saídas das demos):

```bash
python3 scripts/check_docs.py              # conferências estáticas
python3 scripts/check_docs.py --run        # também compila e compara as saídas mostradas com as das demos
python3 scripts/check_docs.py --siblings   # também os links para os outros cadernos, clonados ao lado
scripts/run_all.sh                         # roda todas as demos e falha se alguma der erro
```

O GitHub Actions (`.github/workflows/check.yml`) roda, a cada push, o `run_all.sh` e o `check_docs.py --run`. O `--siblings` precisa dos outros cadernos clonados ao lado e fica para rodar localmente.

## Exemplos

| # | Exemplo | Nível | Cenário | Código | Página |
|---|---|---|---|---|---|
| 01 | Factory Method | 1 · Criar | Notificações por canal | `factorymethod` | [página](docs/nivel-1/01-factory-method.html) |
| 02 | Abstract Factory | 1 · Criar | Infra de nuvem (AWS, GCP, local) | `abstractfactory` | [página](docs/nivel-1/02-abstract-factory.html) |
| 03 | Builder | 1 · Criar | Requisição HTTP | `builder` | [página](docs/nivel-1/03-builder.html) |
| 04 | Prototype | 1 · Criar | Modelos de proposta comercial | `prototype` | [página](docs/nivel-1/04-prototype.html) |
| 05 | Singleton | 1 · Criar | Configuração e gerador de ids | `singleton` | [página](docs/nivel-1/05-singleton.html) |
| 06 | Adapter | 2 · Compor | Gateways de pagamento | `adapter` | [página](docs/nivel-2/06-adapter.html) |
| 07 | Decorator | 2 · Compor | Cliente de câmbio com camadas | `decorator` | [página](docs/nivel-2/07-decorator.html) |
| 08 | Proxy | 2 · Compor | Catálogo remoto | `proxy` | [página](docs/nivel-2/08-proxy.html) |
| 09 | Composite | 2 · Compor | Kits de produtos no carrinho | `composite` | [página](docs/nivel-2/09-composite.html) |
| 10 | Facade | 2 · Compor | Checkout com cinco subsistemas | `facade` | [página](docs/nivel-2/10-facade.html) |
| 11 | Bridge | 2 · Compor | Relatórios × formatos | `bridge` | [página](docs/nivel-2/11-bridge.html) |
| 12 | Flyweight | 2 · Compor | Marcadores de entrega no mapa | `flyweight` | [página](docs/nivel-2/12-flyweight.html) |
| 13 | Strategy | 3 · Decidir | Cálculo de frete | `strategy` | [página](docs/nivel-3/13-strategy.html) |
| 14 | State | 3 · Decidir | Ciclo de vida do pedido | `state` | [página](docs/nivel-3/14-state.html) |
| 15 | Command | 3 · Decidir | Editor de texto com undo/redo | `command` | [página](docs/nivel-3/15-command.html) |
| 16 | Template Method | 3 · Decidir | Importação de catálogo de fornecedores | `templatemethod` | [página](docs/nivel-3/16-template-method.html) |
| 17 | Chain of Responsibility | 3 · Decidir | Aprovação de reembolsos por alçada | `chainofresponsibility` | [página](docs/nivel-3/17-chain-of-responsibility.html) |
| 18 | Memento | 3 · Decidir | Versões de uma cotação B2B | `memento` | [página](docs/nivel-3/18-memento.html) |
| 19 | Observer | 4 · Conversar e percorrer | Pedido pago e seus efeitos | `observer` | [página](docs/nivel-4/19-observer.html) |
| 20 | Mediator | 4 · Conversar e percorrer | Tela de checkout com campos interdependentes | `mediator` | [página](docs/nivel-4/20-mediator.html) |
| 21 | Iterator | 4 · Conversar e percorrer | API de pedidos paginada | `iterator` | [página](docs/nivel-4/21-iterator.html) |
| 22 | Visitor | 4 · Conversar e percorrer | Imposto, caixa e e-mail sobre os itens de um pedido | `visitor` | [página](docs/nivel-4/22-visitor.html) |
| 23 | Interpreter | 4 · Conversar e percorrer | Regras de promoção escritas pelo marketing | `interpreter` | [página](docs/nivel-4/23-interpreter.html) |
| 24 | MVP e MVVM | 5 · A tela | Carrinho de compras com tela principal e mini-carrinho no cabeçalho | `mvvm` | [página](docs/nivel-5/24-mvvm.html) |
| 25 | Store e reducer (Flux e Redux) | 5 · A tela | Lista de tarefas com adicionar, concluir, remover, desfazer e refazer | `store` | [página](docs/nivel-5/25-store-reducer.html) |

O código de cada exemplo fica em `src/main/java/gof/<pacote>`.

## Origem

Os vinte e cinco exemplos vieram do [design-pattern-learning](https://github.com/flaviolovatti/design-pattern-learning), na reorganização por tema (antes 06, 07, 08, 09, 10, 11, 03, 12, 13, 14, 15, 16, 01, 05, 04, 17, 18, 19, 02, 21, 20, 22, 23, 56 e 57).
