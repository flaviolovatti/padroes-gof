package gof.visitor;

import static gof.common.Console.brl;
import static gof.common.Console.say;
import static gof.common.Console.section;
import static gof.common.Console.title;

import gof.visitor.after.ConfirmationEmail;
import gof.visitor.after.Items;
import gof.visitor.after.LoyaltyPoints;
import gof.visitor.after.PackingVisitor;
import gof.visitor.after.TaxVisitor;
import gof.visitor.before.Packing;
import gof.visitor.before.TaxCalculator;
import gof.visitor.modern.Item;
import gof.visitor.modern.Orders;
import gof.common.Checks;

import java.util.List;
import java.util.Locale;

/**
 * Demo do Visitor com os itens de um pedido em 4 cenários.
 * Acompanhe a saída junto com docs/nivel-4/22-visitor.html.
 */
public class VisitorDemo {

    public static void main(String[] args) {
        Locale.setDefault(Locale.forLanguageTag("pt-BR"));
        scenario1_before();
        scenario2_after();
        scenario3_newOperation();
        scenario4_modern();
    }

    // ---------- os pedidos, nas três versões dos tipos ----------

    static List<gof.visitor.before.Items.Item> beforeHomeOffice() {
        return List.of(
                new gof.visitor.before.Items.Physical("Cadeira ergonômica", 129_900, 14_000),
                new gof.visitor.before.Items.Physical("Mouse sem fio", 14_990, 120),
                new gof.visitor.before.Items.Digital("Curso de Excel", 19_900),
                new gof.visitor.before.Items.Service("Montagem da cadeira", 8_000, 1),
                new gof.visitor.before.Items.GiftCard(10_000));
    }

    static List<gof.visitor.before.Items.Item> beforeCoffee() {
        return List.of(
                new gof.visitor.before.Items.Digital("Curso de Excel", 19_900),
                new gof.visitor.before.Items.Subscription("Clube do café 1 kg", 8_990, 12, 1_000));
    }

    static List<Items.Item> afterHomeOffice() {
        return List.of(
                new Items.Physical("Cadeira ergonômica", 129_900, 14_000),
                new Items.Physical("Mouse sem fio", 14_990, 120),
                new Items.Digital("Curso de Excel", 19_900),
                new Items.Service("Montagem da cadeira", 8_000, 1),
                new Items.GiftCard(10_000));
    }

    static List<Items.Item> afterCoffee() {
        return List.of(
                new Items.Digital("Curso de Excel", 19_900),
                new Items.Subscription("Clube do café 1 kg", 8_990, 12, 1_000));
    }

    static List<Item> modernHomeOffice() {
        return List.of(
                new Item.Physical("Cadeira ergonômica", 129_900, 14_000),
                new Item.Physical("Mouse sem fio", 14_990, 120),
                new Item.Digital("Curso de Excel", 19_900),
                new Item.Service("Montagem da cadeira", 8_000, 1),
                new Item.GiftCard(10_000));
    }

    static List<Item> modernCoffee() {
        return List.of(
                new Item.Digital("Curso de Excel", 19_900),
                new Item.Subscription("Clube do café 1 kg", 8_990, 12, 1_000));
    }

    // ---------- cenários ----------

    static void scenario1_before() {
        title("Cenário 1 — Antes: cada operação descobre o tipo com instanceof");
        var tax = new TaxCalculator();
        var packing = new Packing();
        var email = new gof.visitor.before.ConfirmationEmail();

        section("Pedido 1: home office (físico, digital, serviço e vale-presente)");
        var p1 = beforeHomeOffice();
        printBefore(p1, tax, packing, email);
        Checks.equal(27_475L, tax.total(p1), "antes: imposto do pedido 1 é R$ 274,75");
        Checks.equal(14_120, packing.pack(p1).weightGrams(), "antes: caixa do pedido 1 pesa 14,12 kg");
        Checks.equal(p1.size(), email.lines(p1).size(), "antes: uma linha de e-mail por item no pedido 1");
        say("Tudo certo. São 3 classes, cada uma com a sua cadeia de instanceof sobre os mesmos 4 tipos.");

        section("Requisito novo: assinatura (Clube do café, uma caixa de 1 kg por mês)");
        say("Criamos a classe Subscription. Compila sem mexer em nenhuma operação.");
        var p2 = beforeCoffee();
        printBefore(p2, tax, packing, email);
        Checks.equal(19_900L * 5 / 100, tax.total(p2), "antes: a assinatura cai no else e sai sem ICMS (o bug)");
        Checks.that(!packing.pack(p2).needsDelivery(), "antes: a assinatura não vai na caixa (o bug)");
        Checks.equal(1, email.lines(p2).size(), "antes: a assinatura some do e-mail (o bug)");
        say("💥 Imposto: o else que era do vale-presente pegou a assinatura, e ela saiu sem ICMS (faltam %s).",
                brl(8_990 * 18 / 100));
        say("💥 Caixa: o laço só embala Physical, e o pedido saiu \"sem entrega física\": o café não é enviado.");
        say("💥 E-mail: a cadeia não tem else, e a assinatura simplesmente não aparece na confirmação.");
        say("Três defaults silenciosos, e nenhum erro de compilação para avisar.");
    }

    static void scenario2_after() {
        title("Cenário 2 — Depois: Visitor, uma classe por operação e um método por tipo");
        section("Despacho duplo");
        Items.Item chair = afterHomeOffice().get(0);
        say("cadeira.accept(tax) → Physical.accept chama tax.visitPhysical(cadeira) → %s",
                brl(chair.accept(new TaxVisitor())));
        Checks.equal(129_900L * 18 / 100, chair.accept(new TaxVisitor()), "despacho duplo: a cadeira paga ICMS de 18%");
        say("O item escolhe o método (pelo próprio tipo); o visitante escolhe a operação. Nenhum instanceof.");

        section("Pedido 1: home office");
        printAfter(afterHomeOffice());
        sameAsBefore(beforeHomeOffice(), afterHomeOffice());
        section("Pedido 2: Curso de Excel + Clube do café");
        printAfter(afterCoffee());
        List<Items.Item> coffee = afterCoffee();
        Checks.equal(19_900L * 5 / 100 + 8_990L * 18 / 100, TaxVisitor.total(coffee), "depois: a assinatura paga ICMS (R$ 26,13 no total)");
        Checks.equal(new PackingVisitor.Box(List.of("Clube do café 1 kg (1ª caixa)"), 1_000), PackingVisitor.pack(coffee),
                "depois: a 1ª caixa do café vai na entrega, com 1 kg");
        Checks.equal(coffee.size(), ConfirmationEmail.lines(coffee).size(), "depois: a assinatura aparece no e-mail");

        section("Como a assinatura entrou");
        say("1. Classe Subscription com accept → visitor.visitSubscription(this).");
        say("2. Método visitSubscription em ItemVisitor, sem default.");
        say("3. O compilador para em TaxVisitor, PackingVisitor e ConfirmationEmail: \"não implementa visitSubscription\".");
        say("Cada decisão (tem ICMS? vai na caixa? o que diz o e-mail?) foi tomada por alguém, em vez de cair num else.");
    }

    static void scenario3_newOperation() {
        title("Cenário 3 — O outro eixo: operação nova é barata, tipo novo é caro");
        section("Programa de pontos: uma classe nova, nenhum item tocado");
        var p1 = afterHomeOffice();
        LoyaltyPoints points = new LoyaltyPoints();
        p1.forEach(i -> say("  %-22s %5d pontos", i.name(), i.accept(points)));
        say("  %-22s %5d pontos", "total", LoyaltyPoints.total(p1));
        Checks.equal(List.of(1_299L, 149L, 398L, 80L, 0L), p1.stream().map(i -> i.accept(points)).toList(),
                "pontos: 1 por real, 2 no digital, 0 no vale-presente");
        Checks.equal(1_926L, LoyaltyPoints.total(p1), "pontos do pedido 1: 1926");
        say("1 ponto por real, 2 no digital, nenhum no vale-presente. Physical, Digital etc. continuam iguais.");

        section("A conta dos dois eixos");
        say("%-34s %-30s %s", "", "tipo novo (Subscription)", "operação nova (pontos)");
        say("%-34s %-30s %s", "instanceof espalhado (antes)", "compila e erra calado", "1 classe com mais uma cadeia");
        say("%-34s %-30s %s", "método em Item (polimorfismo)", "1 classe, o compilador cobra", "1 método em cada tipo");
        say("%-34s %-30s %s", "Visitor", "1 método em cada visitante", "1 classe, nada mais");
        say("Visitor é para quando os tipos mudam pouco e as operações mudam muito.");
        say("Pôr tax(), pack(), emailLine() e points() em Item misturaria fiscal, logística e marketing na mesma classe.");
    }

    static void scenario4_modern() {
        title("Cenário 4 — Moderno: sealed + switch com pattern matching faz o papel do Visitor");
        section("Os mesmos pedidos, sem accept nem interface de visitante");
        for (List<Item> order : List.of(modernHomeOffice(), modernCoffee())) {
            say("imposto %s · caixa %s · pontos %d", brl(Orders.totalTax(order)),
                    weight(Orders.totalWeight(order)), Orders.totalPoints(order));
            order.forEach(i -> say("    %s", Orders.emailLine(i)));
        }
        sameAsVisitors(modernHomeOffice(), afterHomeOffice());
        sameAsVisitors(modernCoffee(), afterCoffee());
        section("O que o switch dá de graça");
        say("Exaustividade: sem default, um record novo no sealed quebra cada switch de Orders,");
        say("exatamente como visitSubscription quebrou os visitantes. Mas um \"default ->\" desliga a checagem.");
        say("Guardas: \"case Physical p when p.weightGrams() >= 10_000\" mandou a cadeira de 14 kg para a");
        say("transportadora, uma regra nova em uma linha, sem tipo novo nem visitante novo.");
        say("Desconstrução: \"case Service(var name, var price, int hours)\" lê os componentes do record direto.");
        say("O Visitor clássico continua valendo quando a hierarquia não é selada (código de terceiros, Java antigo)");
        say("ou quando o visitante também percorre uma árvore, como os TreeVisitor do javac.");
    }

    // ---------- conferências ----------

    /** Depois = antes nos pedidos que o antes já acertava (sem assinatura). */
    private static void sameAsBefore(List<gof.visitor.before.Items.Item> before, List<Items.Item> after) {
        Checks.equal(new TaxCalculator().total(before), TaxVisitor.total(after), "depois = antes no imposto do pedido 1");
        Packing.Box old = new Packing().pack(before);
        PackingVisitor.Box box = PackingVisitor.pack(after);
        Checks.equal(old.items(), box.items(), "depois = antes nos itens da caixa do pedido 1");
        Checks.equal(old.weightGrams(), box.weightGrams(), "depois = antes no peso da caixa do pedido 1");
        Checks.equal(new gof.visitor.before.ConfirmationEmail().lines(before), ConfirmationEmail.lines(after),
                "depois = antes nas linhas do e-mail do pedido 1");
    }

    /** Moderno = visitantes em imposto, peso e pontos; no e-mail, só a guarda dos 10 kg muda a linha. */
    private static void sameAsVisitors(List<Item> modern, List<Items.Item> after) {
        Checks.equal(TaxVisitor.total(after), Orders.totalTax(modern), "moderno = visitante no imposto");
        Checks.equal(PackingVisitor.pack(after).weightGrams(), Orders.totalWeight(modern), "moderno = visitante no peso da caixa");
        Checks.equal(LoyaltyPoints.total(after), Orders.totalPoints(modern), "moderno = visitante nos pontos");
        List<String> lines = ConfirmationEmail.lines(after);
        for (int i = 0; i < modern.size(); i++) {
            boolean heavy = modern.get(i) instanceof Item.Physical p && p.weightGrams() >= 10_000;
            String line = Orders.emailLine(modern.get(i));
            Checks.that(heavy ? line.contains("transportadora") : line.equals(lines.get(i)),
                    "moderno: e-mail igual ao visitante, salvo item de 10 kg ou mais (transportadora)");
        }
    }

    // ---------- impressão ----------

    private static void printBefore(List<gof.visitor.before.Items.Item> items, TaxCalculator tax,
                                    Packing packing, gof.visitor.before.ConfirmationEmail email) {
        Packing.Box box = packing.pack(items);
        say("imposto: %s", brl(tax.total(items)));
        say("caixa:   %s", box.needsDelivery() ? String.join(", ", box.items()) + " · " + weight(box.weightGrams())
                : "sem entrega física");
        say("e-mail:  %d linha(s) para %d item(ns)", email.lines(items).size(), items.size());
        email.lines(items).forEach(l -> say("    %s", l));
    }

    private static void printAfter(List<Items.Item> items) {
        PackingVisitor.Box box = PackingVisitor.pack(items);
        List<String> lines = ConfirmationEmail.lines(items);
        say("imposto: %s", brl(TaxVisitor.total(items)));
        say("caixa:   %s", box.needsDelivery() ? String.join(", ", box.items()) + " · " + weight(box.weightGrams())
                : "sem entrega física");
        say("e-mail:  %d linha(s) para %d item(ns)", lines.size(), items.size());
        lines.forEach(l -> say("    %s", l));
    }

    private static String weight(int grams) {
        return grams == 0 ? "sem entrega física" : String.format("%.2f kg", grams / 1000.0);
    }
}
