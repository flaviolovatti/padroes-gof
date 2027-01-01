package gof.strategy;

import static gof.common.Console.brl;
import static gof.common.Console.say;
import static gof.common.Console.section;
import static gof.common.Console.title;

import gof.common.Checks;

import gof.strategy.after.Carrier;
import gof.strategy.after.Checkout;
import gof.strategy.after.Motoboy;
import gof.strategy.after.Pac;
import gof.strategy.after.Pickup;
import gof.strategy.after.Sedex;
import gof.strategy.after.ShippingStrategy;
import gof.strategy.before.ShippingCalculator;
import gof.strategy.modern.Shipping;

import java.util.List;
import java.util.Locale;

/**
 * Demo do Strategy com cálculo de frete em 4 cenários.
 * Acompanhe a saída junto com docs/nivel-3/13-strategy.html.
 */
public class StrategyDemo {

    static final Parcel SMALL_NEARBY = new Parcel(1.2, 8, 8_990);     // fone de ouvido, 8 km
    static final Parcel HEAVY_FAR = new Parcel(24, 1_150, 189_900);   // geladeira, 1.150 km

    public static void main(String[] args) {
        Locale.setDefault(Locale.forLanguageTag("pt-BR"));
        scenario1_before();
        scenario2_after();
        scenario3_choicePolicy();
        scenario4_modern();
    }

    static void scenario1_before() {
        title("Cenário 1 — Antes: um switch por pergunta");
        ShippingCalculator calc = new ShippingCalculator();
        say("Pacote pequeno, perto: %s", SMALL_NEARBY);
        for (String m : List.of("PAC", "SEDEX", "MOTOBOY", "RETIRADA")) {
            say("  %-15s %12s  %d dia(s)", m, brl(calc.cost(m, SMALL_NEARBY)), calc.days(m, SMALL_NEARBY));
        }

        section("Chega o requisito: transportadora para cargas pesadas");
        say("O dev adiciona o case em cost()... e esquece o de days().");
        say("Pacote pesado, longe: %s", HEAVY_FAR);
        say("  custo:  %s  (compilou e funciona)", brl(calc.cost("TRANSPORTADORA", HEAVY_FAR)));
        boolean forgotten = false;
        try {
            calc.days("TRANSPORTADORA", HEAVY_FAR);
        } catch (IllegalArgumentException e) {
            forgotten = true;
            say("  prazo:  💥 %s", e.getMessage());
            say("  O compilador não tinha como avisar: o switch aceita qualquer String.");
        }
        Checks.that(forgotten, "antes: o case esquecido em days() só aparece em execução");

        section("E a elegibilidade fica no meio do cálculo");
        try {
            calc.cost("MOTOBOY", HEAVY_FAR);
        } catch (IllegalArgumentException e) {
            say("  Para saber se o motoboy atende, a tela precisa chamar cost() e capturar exceção: %s", e.getMessage());
        }
    }

    static void scenario2_after() {
        title("Cenário 2 — Depois: uma classe por modalidade, o Checkout não muda");
        List<ShippingStrategy> strategies = List.of(new Pac(), new Sedex(), new Motoboy(), new Pickup());
        Checkout checkout = new Checkout(strategies);
        printQuotes("Pacote pequeno, perto", checkout, SMALL_NEARBY);
        printQuotes("Pacote pesado, longe (motoboy some sozinho: supports() = false)", checkout, HEAVY_FAR);
        Checks.equal(4, checkout.quotes(SMALL_NEARBY).size(), "pacote pequeno: as 4 modalidades atendem");
        Checks.that(checkout.quotes(HEAVY_FAR).stream().noneMatch(q -> q.method().equals("MOTOBOY")), "pacote pesado: o motoboy não cota");
        sameAsBefore(checkout, SMALL_NEARBY);
        sameAsBefore(checkout, HEAVY_FAR);

        section("Requisito novo: transportadora = 1 arquivo novo (Carrier.java)");
        Checkout withCarrier = new Checkout(List.of(new Pac(), new Sedex(), new Motoboy(), new Pickup(), new Carrier()));
        printQuotes("Pacote pesado, longe", withCarrier, HEAVY_FAR);
        List<Checkout.Quote> withNew = withCarrier.quotes(HEAVY_FAR);
        Checks.equal(checkout.quotes(HEAVY_FAR), withNew.subList(0, withNew.size() - 1), "a estratégia nova não muda as cotações que já existiam");
        Checks.equal(new ShippingCalculator().cost("TRANSPORTADORA", HEAVY_FAR), withNew.getLast().cents(), "transportadora: mesmo custo que o case do antes");
        say("Arquivos alterados: 0. Arquivos novos: 1. Esquecer days() não compila.");

        section("Estratégia com configuração: SEDEX com 30% de desconto de contrato");
        Checkout b2b = new Checkout(List.of(new Pac(), new Sedex(0.30), new Carrier()));
        printQuotes("Cliente B2B, pacote pesado", b2b, HEAVY_FAR);
        Checks.equal(Math.round(new Sedex().cost(HEAVY_FAR) * 0.70), new Sedex(0.30).cost(HEAVY_FAR), "SEDEX com contrato: 30% de desconto");
    }

    static void scenario3_choicePolicy() {
        title("Cenário 3 — A política de escolha também é uma estratégia (Comparator)");
        say("Só entrega em casa (sem retirada), para a escolha ficar interessante.");
        Checkout checkout = new Checkout(List.of(new Pac(), new Sedex(), new Motoboy(), new Carrier()));
        for (Parcel p : List.of(SMALL_NEARBY, HEAVY_FAR)) {
            say("%s", p);
            say("  mais barato:      %s", fmt(checkout.best(p, Checkout.CHEAPEST).orElseThrow()));
            say("  mais rápido:      %s", fmt(checkout.best(p, Checkout.FASTEST).orElseThrow()));
            say("  custo-benefício:  %s   (cada dia de espera custa R$ 5,00)", fmt(checkout.best(p, Checkout.BEST_VALUE).orElseThrow()));
            List<Checkout.Quote> qs = checkout.quotes(p);
            long minCents = qs.stream().mapToLong(Checkout.Quote::cents).min().orElseThrow();
            int minDays = qs.stream().mapToInt(Checkout.Quote::days).min().orElseThrow();
            long minValue = qs.stream().mapToLong(q -> q.cents() + 500L * q.days()).min().orElseThrow();
            Checks.equal(minCents, checkout.best(p, Checkout.CHEAPEST).orElseThrow().cents(), "mais barato = menor custo entre as cotações");
            Checks.equal(minDays, checkout.best(p, Checkout.FASTEST).orElseThrow().days(), "mais rápido = menor prazo entre as cotações");
            Checkout.Quote bv = checkout.best(p, Checkout.BEST_VALUE).orElseThrow();
            Checks.equal(minValue, bv.cents() + 500L * bv.days(), "custo-benefício = menor custo + R$ 5 por dia");
        }
        say("Três políticas, zero ifs: o Checkout recebe um Comparator e não sabe qual é.");
    }

    static void scenario4_modern() {
        title("Cenário 4 — Moderno: estratégia como função (record + lambdas)");
        List<Shipping> options = new java.util.ArrayList<>(Shipping.DEFAULTS);
        options.replaceAll(s -> s.id().equals("PAC") ? s.freeAbove(10_000) : s);   // PAC grátis a partir de R$ 100
        for (Parcel p : List.of(SMALL_NEARBY, HEAVY_FAR)) {
            say("%s", p);
            options.stream()
                    .filter(s -> s.supports().test(p))
                    .forEach(s -> say("  %-22s %12s  %d dia(s)", s.id(), brl(s.cost().applyAsLong(p)), s.days().applyAsInt(p)));
            Checkout classic = new Checkout(List.of(new Pac(), new Sedex(), new Motoboy(), new Pickup()));
            List<Shipping> eligible = Shipping.DEFAULTS.stream().filter(s -> s.supports().test(p)).toList();
            Checks.equal(classic.quotes(p).stream().map(Checkout.Quote::method).toList(), eligible.stream().map(Shipping::id).toList(),
                    "moderno: as mesmas modalidades elegíveis que as classes");
            for (int i = 0; i < eligible.size(); i++) {
                Checks.equal(classic.quotes(p).get(i).cents(), eligible.get(i).cost().applyAsLong(p), "moderno: mesmo custo que a classe " + eligible.get(i).id());
                Checks.equal(classic.quotes(p).get(i).days(), eligible.get(i).days().applyAsInt(p), "moderno: mesmo prazo que a classe " + eligible.get(i).id());
            }
            long pacPromo = options.stream().filter(s -> s.id().startsWith("PAC")).findFirst().orElseThrow().cost().applyAsLong(p);
            Checks.that(p.declaredCents() >= 10_000 ? pacPromo == 0 : pacPromo == new Pac().cost(p), "PAC grátis só a partir de R$ 100");
        }
        say("Bom para regras curtas e montadas por configuração.");
        say("Ruim quando a estratégia cresce: lambda não tem nome no stack trace nem lugar óbvio para teste.");
    }

    /** Depois = antes: cada cotação do Checkout dá o custo e o prazo do switch antigo; o que o antes recusa, o depois não cota. */
    private static void sameAsBefore(Checkout checkout, Parcel p) {
        ShippingCalculator calc = new ShippingCalculator();
        List<String> quoted = checkout.quotes(p).stream().map(Checkout.Quote::method).toList();
        for (Checkout.Quote q : checkout.quotes(p)) {
            Checks.equal(calc.cost(q.method(), p), q.cents(), "depois = antes no custo de " + q.method());
            Checks.equal(calc.days(q.method(), p), q.days(), "depois = antes no prazo de " + q.method());
        }
        for (String m : List.of("PAC", "SEDEX", "MOTOBOY", "RETIRADA")) {
            if (quoted.contains(m)) continue;
            boolean refused = false;
            try {
                calc.cost(m, p);
            } catch (IllegalArgumentException e) {
                refused = true;
            }
            Checks.that(refused, "o depois só deixa de cotar " + m + " quando o antes também recusa");
        }
    }

    private static String fmt(Checkout.Quote q) {
        return String.format("%-15s %10s em %d dia(s)", q.method(), brl(q.cents()), q.days());
    }

    private static void printQuotes(String label, Checkout checkout, Parcel p) {
        say("%s: %s", label, p);
        for (Checkout.Quote q : checkout.quotes(p)) {
            say("  %-17s %12s  %d dia(s)", q.method(), brl(q.cents()), q.days());
        }
    }
}
