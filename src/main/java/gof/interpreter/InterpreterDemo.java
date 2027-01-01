package gof.interpreter;

import static gof.common.Console.say;
import static gof.common.Console.section;
import static gof.common.Console.title;

import gof.interpreter.Promotions.Rule;
import gof.interpreter.after.Promotion;
import gof.interpreter.before.PromotionEngine;
import gof.interpreter.modern.Rules;
import gof.interpreter.modern.Rules.Expr;
import gof.common.Checks;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Demo do Interpreter com as regras de promoção do painel de marketing, em 4 cenários.
 * Acompanhe a saída junto com docs/nivel-4/23-interpreter.html.
 */
public class InterpreterDemo {

    static final String ATACADO_CORRIGIDA = "itens >= 3 e subtotal >= 300";

    /** O que cada promoção deveria dar para Ana, Bruno, Carla e Diego (a tabela do cenário 2). */
    static final List<List<Boolean>> INTENDED = List.of(
            List.of(false, false, false, true),
            List.of(true, true, false, false),
            List.of(false, true, false, false),
            List.of(false, false, true, true));

    public static void main(String[] args) {
        Locale.setDefault(Locale.forLanguageTag("pt-BR"));
        scenario1_before();
        scenario2_after();
        scenario3_grammar();
        scenario4_modern();
    }

    static void scenario1_before() {
        title("Cenário 1 — Antes: a regra é avaliada direto do texto, a cada checkout");
        PromotionEngine engine = new PromotionEngine();
        header();
        List<List<Boolean>> before = new ArrayList<>();
        for (Rule rule : Promotions.ALL) {
            List<Boolean> got1 = new ArrayList<>();
            before.add(got1);
            Promotion expected = Promotion.define(rule.name(), rule == Promotions.ATACADO ? ATACADO_CORRIGIDA : rule.source());
            List<String> cells = new ArrayList<>();
            for (Cart c : Customers.ALL) {
                boolean got = engine.applies(rule, c);
                got1.add(got);
                boolean want = expected.appliesTo(c);
                cells.add((got ? "sim" : "não") + (got != want ? " 💥" : ""));
            }
            row(rule.name(), cells);
        }
        Checks.equal(INTENDED.get(0), before.get(0), "antes: frete grátis SP já saía certo");
        Checks.equal(List.of(false, true, false, false), before.get(1), "antes: boas-vindas da esquerda para a direita deixa a Ana VIP sem (o bug)");
        Checks.equal(List.of(false, false, false, false), before.get(2), "antes: games estoura para todos e some (o bug)");
        Checks.equal(List.of(false, false, false, false), before.get(3), "antes: \"3OO\" estoura em cada checkout (o bug)");
        Checks.equal(8, engine.log().size(), "antes: 8 erros no log (games e leve 3+ para os 4 clientes)");
        section("O que deu errado");
        say("💥 Boas-vindas: \"vip ou primeira_compra e subtotal >= 200\" foi lida da esquerda para a direita,");
        say("   como (vip ou primeira_compra) e subtotal >= 200. A Ana é VIP com R$ 150 e ficou sem.");
        say("💥 Games: o avaliador não conhece \"não\" nem parênteses. Estourou para todos, e a promoção sumiu.");
        say("💥 Leve 3+: \"3OO\" (letra O) foi salvo sem reclamar e estoura em cada checkout.");
        say("O log, que ninguém lê, tem %d entradas:", engine.log().size());
        engine.log().stream().distinct().limit(3).forEach(l -> say("    %s", l));
        say("    ...");
    }

    static void scenario2_after() {
        title("Cenário 2 — Depois: Interpreter, a regra vira uma árvore de objetos");
        section("Salvar a promoção = analisar a regra");
        List<Promotion> saved = new ArrayList<>();
        List<String> refused = new ArrayList<>();
        for (Rule rule : Promotions.ALL) {
            try {
                Promotion p = Promotion.define(rule.name(), rule.source());
                saved.add(p);
                say("✓ %-20s %s", rule.name(), p.condition());
            } catch (RuleSyntaxException e) {
                say("✗ %-20s não salva: %s", rule.name(), e.getMessage());
                refused.add(rule.name() + ": " + e.getMessage());
                for (String line : e.pointer(rule.source()).split("\n")) {
                    say("      %s", line);
                }
            }
        }
        say("Os parênteses no toString mostram como a regra foi entendida: \"e\" liga mais forte que \"ou\".");
        say("O marketing corrige para \"%s\" e salva.", ATACADO_CORRIGIDA);
        Checks.equal(List.of("Leve 3+: coluna 26: número inválido '3OO'"), refused, "depois: só o 3OO é recusado, ao salvar, com a coluna");
        Checks.equal("(vip ou (primeira_compra e subtotal >= 200))", saved.get(1).condition().toString(), "depois: \"e\" liga mais forte que \"ou\"");
        saved.add(Promotion.define(Promotions.ATACADO.name(), ATACADO_CORRIGIDA));

        section("Checkout");
        header();
        for (Promotion p : saved) {
            row(p.name(), Customers.ALL.stream().map(c -> p.appliesTo(c) ? "sim" : "não").toList());
        }
        Checks.equal(INTENDED, saved.stream().map(p -> Customers.ALL.stream().map(p::appliesTo).toList()).toList(),
                "depois: cada promoção dá o resultado pretendido para os 4 clientes");
        say("Cada nó sabe se interpretar: Or chama left e right, Compare lê o campo do carrinho.");
        say("Nenhuma promoção salva lança exceção no checkout: o parser já recusou o que não fazia sentido.");
    }

    static void scenario3_grammar() {
        title("Cenário 3 — A gramática cresce: uma classe nova por regra");
        section("Operador novo: em");
        String games2 = "categorias contém \"games\" e não uf em (\"AM\", \"RR\", \"AC\")";
        Promotion p = Promotion.define("Games fora do Norte", games2);
        say("%s", games2);
        say("  → %s", p.condition());
        say("  %s", String.join(" · ", Customers.ALL.stream().map(c -> c.customer() + ": " + yn(p.appliesTo(c))).toList()));
        Checks.equal(INTENDED.get(2), Customers.ALL.stream().map(p::appliesTo).toList(), "operador em: mesmo resultado que a regra com ou");
        say("Custo: o record In (interpret + toString) e um ramo em RuleParser.primary(). Nenhum outro nó mudou.");

        section("Erros que o parser pega na hora de salvar");
        int rejected = 0;
        for (String bad : List.of("uf >= \"SP\"", "subtotal > \"300\"", "categoria contém \"games\"",
                "vip e (subtotal > 100", "subtotal >= 1.299,90 ou")) {
            try {
                Promotion.define("teste", bad);
                say("✓ %s", bad);
            } catch (RuleSyntaxException e) {
                say("✗ %-28s %s", bad, e.getMessage());
                rejected++;
            }
        }
        Checks.equal(5, rejected, "o parser recusa as 5 regras erradas ao salvar");

        section("Até onde vai");
        say("Uma classe por regra da gramática é ótimo para uma linguagem pequena como esta.");
        say("Com datas, funções, aritmética e dez níveis de precedência, o número de classes explode:");
        say("aí entra um gerador de parser (ANTLR) ou uma linguagem pronta (SpEL, CEL, JSON Logic).");
    }

    static void scenario4_modern() {
        title("Cenário 4 — Moderno: a árvore como dado, as operações como funções");
        Expr boasVindas = Rules.parse(Promotions.BOAS_VINDAS.source());
        Expr games = Rules.parse(Promotions.GAMES.source());

        section("Operação 1 e 2: avaliar e mostrar");
        say("%s", Rules.show(boasVindas));
        say("  %s", String.join(" · ", Customers.ALL.stream().map(c -> c.customer() + ": " + yn(Rules.eval(boasVindas, c))).toList()));
        Checks.equal(Promotion.define("x", Promotions.BOAS_VINDAS.source()).condition().toString(), Rules.show(boasVindas),
                "moderno: show() mostra a mesma árvore que o after");
        List<String> sources = List.of(Promotions.FRETE_SP.source(), Promotions.BOAS_VINDAS.source(), Promotions.GAMES.source(), ATACADO_CORRIGIDA);
        Checks.equal(INTENDED, sources.stream().map(src -> Customers.ALL.stream().map(c -> Rules.eval(Rules.parse(src), c)).toList()).toList(),
                "moderno = after: mesmo resultado para as 4 promoções e os 4 clientes");

        section("Operação 3: explicar ao atendimento por que a Ana ganhou");
        List<String> why = Rules.explain(boasVindas, Customers.ANA);
        why.forEach(l -> say("  %s", l));
        Checks.that(why.getFirst().startsWith("✓") && why.get(1).equals("  ✓ vip"), "explicar: a Ana ganhou por ser VIP");
        section("... e por que a Carla não ganhou o de games");
        Rules.explain(games, Customers.CARLA).forEach(l -> say("  %s", l));

        section("Operação 4: quais campos a regra lê");
        Checks.equal(Set.of(Field.UF, Field.CATEGORIAS), Rules.fields(games), "games lê só uf e categorias");
        say("games lê %s: se o checkout parar de mandar a UF, o painel sabe quais promoções quebram.",
                Rules.fields(games).stream().map(Field::word).toList());

        section("Operação 5: compilar para Predicate<Cart>");
        Predicate<Cart> compiled = Rules.compile(games);
        for (Cart c : Customers.ALL) {
            Checks.equal(Rules.eval(games, c), compiled.test(c), "compilado = interpretado para " + c.customer());
        }
        Checks.equal(List.of("Bruno"), Customers.ALL.stream().filter(compiled).map(Cart::customer).toList(), "games compilado: só o Bruno");
        say("Customers.ALL.stream().filter(compiled) → %s",
                Customers.ALL.stream().filter(compiled).map(Cart::customer).toList());
        say("A árvore é percorrida uma vez, na compilação; depois são só lambdas encadeadas.");
        say("Cinco operações sobre os mesmos records, cada uma com um switch exaustivo: é o Visitor do 22.");
        say("Com Interpreter clássico, cada operação nova seria um método novo em cada uma das 7 classes de nó do after.");
    }

    private static String yn(boolean b) {
        return b ? "sim" : "não";
    }

    private static void header() {
        say("%-22s %-10s %-10s %-10s %s", "promoção", "Ana", "Bruno", "Carla", "Diego");
    }

    private static void row(String name, List<String> cells) {
        StringBuilder sb = new StringBuilder(String.format("%-22s", name));
        cells.forEach(c -> sb.append(String.format(" %-10s", c)));
        say("%s", sb.toString().stripTrailing());
    }
}
