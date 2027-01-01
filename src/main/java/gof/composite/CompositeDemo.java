package gof.composite;

import static gof.common.Console.brl;
import static gof.common.Console.say;
import static gof.common.Console.section;
import static gof.common.Console.title;

import gof.common.Checks;

import gof.composite.after.Bundle;
import gof.composite.after.CartItem;
import gof.composite.after.Product;
import gof.composite.before.Cart;
import gof.composite.modern.Item;

import java.util.List;
import java.util.Locale;

/**
 * Demo do Composite com kits de produtos em 4 cenários.
 * Acompanhe a saída junto com docs/nivel-2/09-composite.html.
 */
public class CompositeDemo {

    public static void main(String[] args) {
        Locale.setDefault(Locale.forLanguageTag("pt-BR"));
        scenario1_before();
        scenario2_after();
        scenario3_cycles();
        scenario4_modern();
    }

    /** O total certo, calculado à mão: o desconto de cada kit vale sobre tudo o que está dentro dele. */
    static final long EXPECTED_CENTS = Math.round((149_990 + Math.round((24_990 + 12_990) * 0.90)) * 0.95) + 3_990;

    static void scenario1_before() {
        title("Cenário 1 — Antes: instanceof em cada nível da árvore");
        Cart cart = new Cart();
        Cart.Kit perifericos = new Cart.Kit("Kit Periféricos", 0.10);
        perifericos.contents.add(new Cart.Product("Teclado", 24_990, 0.9));
        perifericos.contents.add(new Cart.Product("Mouse", 12_990, 0.2));
        Cart.Kit homeOffice = new Cart.Kit("Kit Home Office", 0.05);
        homeOffice.contents.add(new Cart.Product("Monitor 27\"", 149_990, 6.5));
        homeOffice.contents.add(perifericos);                  // kit dentro de kit
        cart.lines.add(homeOffice);
        cart.lines.add(new Cart.Product("Cabo HDMI", 3_990, 0.1));
        say("Carrinho: Kit Home Office (Monitor + Kit Periféricos) + Cabo HDMI");
        say("Total calculado: %s   Peso: %.1f kg", brl(cart.totalCents()), cart.totalKg());
        long expected = Math.round((149_990 + Math.round((24_990 + 12_990) * 0.90)) * 0.95) + 3_990;
        say("Total correto:   %s   Peso: 7,7 kg", brl(expected));
        say("💥 Teclado e mouse saíram de graça: o terceiro nível não estava no instanceof.");
        Checks.equal(EXPECTED_CENTS, expected, "o total correto é o da fórmula");
        Checks.that(cart.totalCents() < expected && Math.abs(cart.totalKg() - 6.6) < 1e-9, "antes: o terceiro nível some do total e do peso");
    }

    static CartItem sampleCart() {
        Bundle perifericos = new Bundle("Kit Periféricos", 0.10)
                .add(new Product("Teclado", 24_990, 0.9))
                .add(new Product("Mouse", 12_990, 0.2));
        Bundle homeOffice = new Bundle("Kit Home Office", 0.05)
                .add(new Product("Monitor 27\"", 149_990, 6.5))
                .add(perifericos);
        return new Bundle("Carrinho", 0)
                .add(homeOffice)
                .add(new Product("Cabo HDMI", 3_990, 0.1));
    }

    static void scenario2_after() {
        title("Cenário 2 — Depois: produto e kit respondem às mesmas perguntas");
        CartItem cart = sampleCart();
        StringBuilder sb = new StringBuilder();
        cart.render(sb, "  ");
        System.out.print(sb);
        say("Total: %s   Peso: %.1f kg   Unidades: %d", brl(cart.cents()), cart.kg(), cart.units());
        Checks.equal(EXPECTED_CENTS, cart.cents(), "depois: o composto acerta o total em qualquer profundidade");
        Checks.that(Math.abs(cart.kg() - 7.7) < 1e-9 && cart.units() == 4, "depois: peso e unidades contam os quatro produtos");

        section("Uniformidade: o mesmo código para uma folha e para uma árvore");
        for (CartItem i : List.of(new Product("Cabo HDMI", 3_990, 0.1), ((Bundle) cart).children().getFirst(), cart)) {
            say("  %-18s %12s  %4.1f kg  %d un.", i.name(), brl(i.cents()), i.kg(), i.units());
            if (i instanceof Bundle bundle) {
                long sum = bundle.children().stream().mapToLong(CartItem::cents).sum();
                int units = bundle.children().stream().mapToInt(CartItem::units).sum();
                Checks.that(i.cents() <= sum && i.units() == units, "um kit vale no máximo a soma dos filhos e tem as unidades deles");
            }
        }
        say("Kit dentro de kit dentro de kit: nenhuma linha a mais. A recursão cobre qualquer profundidade.");
    }

    static void scenario3_cycles() {
        title("Cenário 3 — O que o composto precisa proteger: ciclos");
        Bundle a = new Bundle("Kit A", 0);
        Bundle b = new Bundle("Kit B", 0).add(a);
        int refused = 0;
        try {
            a.add(b);
        } catch (IllegalArgumentException e) {
            refused++;
            say("Kit A.add(Kit B), sendo que B já contém A: ✗ %s", e.getMessage());
            say("Sem essa checagem, cents() entraria em recursão infinita: StackOverflowError no checkout.");
        }
        try {
            a.add(a);
        } catch (IllegalArgumentException e) {
            refused++;
            say("Kit A.add(Kit A): ✗ %s", e.getMessage());
        }
        Checks.equal(2, refused, "os dois ciclos são recusados");
        Checks.that(a.children().isEmpty() && b.children().size() == 1, "a recusa não deixa a árvore pela metade");
    }

    static void scenario4_modern() {
        title("Cenário 4 — Moderno: árvore selada e operações como funções");
        Item cart = new Item.Bundle("Carrinho", 0, List.of(
                new Item.Bundle("Kit Home Office", 0.05, List.of(
                        new Item.Sku("Monitor 27\"", 149_990, 6.5, "8528"),
                        new Item.Bundle("Kit Periféricos", 0.10, List.of(
                                new Item.Sku("Teclado", 24_990, 0.9, "8471"),
                                new Item.Sku("Mouse", 12_990, 0.2, "8471"))))),
                new Item.Sku("Cabo HDMI", 3_990, 0.1, "8544")));
        say("Total:        %s (igual ao do cenário 2)", brl(Item.cents(cart)));
        say("Profundidade: %d níveis", Item.depth(cart));
        say("Folhas para a expedição: %s", Item.leaves(cart).map(Item.Sku::name).toList());
        say("Imposto (operação nova, nenhum record alterado): %s", brl(Item.taxCents(cart)));
        Checks.equal(sampleCart().cents(), Item.cents(cart), "moderno: o mesmo total do composto clássico");
        Checks.equal(4, Item.depth(cart), "moderno: carrinho, kit, kit e produto");
        Checks.equal(List.of("Monitor 27\"", "Teclado", "Mouse", "Cabo HDMI"), Item.leaves(cart).map(Item.Sku::name).toList(), "as folhas na ordem da árvore");
        say("Records imutáveis: um kit só recebe filhos já prontos, então um ciclo não tem como ser montado.");
    }
}
