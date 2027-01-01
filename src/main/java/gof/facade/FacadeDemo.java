package gof.facade;

import static gof.common.Console.say;
import static gof.common.Console.section;
import static gof.common.Console.title;

import gof.common.Checks;

import gof.facade.Subsystems.World;
import gof.facade.after.CheckoutFacade;
import gof.facade.before.Clients;
import gof.facade.modern.Checkout;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Demo do Facade com o checkout em 4 cenários.
 * Acompanhe a saída junto com docs/nivel-2/10-facade.html.
 */
public class FacadeDemo {

    static final String GOOD = "tok_4242", BAD = "tok_0000";

    public static void main(String[] args) {
        Locale.setDefault(Locale.forLanguageTag("pt-BR"));
        scenario1_before();
        scenario2_facade();
        scenario3_failures();
        scenario4_modern();
    }

    static void scenario1_before() {
        title("Cenário 1 — Antes: cada canal orquestra os cinco subsistemas");
        World w = World.fresh();
        webDeclined = Clients.web(w, "FONE-01", 1, 19_990, BAD, "Rua A, 10", "ana@x.com");
        say("web,    cartão recusado: %s", webDeclined);
        say("        unidades presas no estoque: %d", w.inventory().reservedUnits());
        Checks.equal(0, w.inventory().reservedUnits(), "antes: o canal web libera o estoque na recusa");
        say("mobile, cartão recusado: %s", Clients.mobile(w, "FONE-01", 1, 19_990, BAD, "Rua A, 10", "ana@x.com"));
        say("        unidades presas no estoque: %d  💥 o app esqueceu de liberar", w.inventory().reservedUnits());
        Checks.equal(1, w.inventory().reservedUnits(), "antes: o canal mobile esquece a unidade reservada");
        Subsystems.log.clear();
        say("admin,  cartão recusado: %s", Clients.admin(w, "CABO-02", 2, 9_980, BAD, "Rua B, 20"));
        Subsystems.log.forEach(l -> say("        %s", l));
        say("        💥 NF-e emitida para uma venda que não aconteceu (nota antes do pagamento)");
        Checks.that(Subsystems.log.contains("fiscal: NF-e emitida para PAY-9980"), "antes: o canal admin emite nota antes de cobrar");
    }

    private static String webDeclined;

    static void scenario2_facade() {
        title("Cenário 2 — Depois: uma fachada com a coreografia certa");
        World w = World.fresh();
        CheckoutFacade facade = new CheckoutFacade(w);
        say("web, mobile e admin agora são uma linha: facade.placeOrder(order)");
        String good = facade.placeOrder(new CheckoutFacade.Order("FONE-01", 1, 19_990, GOOD, "Rua A, 10", "ana@x.com"));
        say("cartão bom:     %s", good);
        String declined = facade.placeOrder(new CheckoutFacade.Order("FONE-01", 1, 19_990, BAD, "Rua A, 10", "ana@x.com"));
        say("cartão recusado: %s", declined);
        Checks.that(good.startsWith("ok BR"), "a fachada fecha o pedido com cartão bom");
        Checks.equal(webDeclined, declined, "depois = antes (canal web) na recusa: a mesma resposta");
        Checks.equal(1L, Subsystems.log.stream().filter(l -> l.startsWith("fiscal:")).count(), "nota fiscal só para o pedido pago");
        Checks.equal("estoque: liberou 1× FONE-01", Subsystems.log.getLast(), "a recusa libera o estoque");
        Subsystems.log.forEach(l -> say("  %s", l));
        say("unidades reservadas: %d (só a do pedido aprovado)", w.inventory().reservedUnits());
        Checks.equal(1, w.inventory().reservedUnits(), "só o pedido aprovado segura estoque");

        section("Os subsistemas continuam acessíveis para o que foge do caminho comum");
        w.payments().refund("PAY-19990");
        say("suporte fez um estorno manual direto em Payments: %s", Subsystems.log.getLast());
    }

    static void scenario3_failures() {
        title("Cenário 3 — Falha depois de cobrar, e falha que não importa");
        World w = World.fresh();
        w.invoicing().sefazDown = true;
        CheckoutFacade facade = new CheckoutFacade(w);
        String r = facade.placeOrder(new CheckoutFacade.Order("FONE-01", 1, 19_990, GOOD, "Rua A, 10", "ana@x.com"));
        say("SEFAZ fora do ar: %s", r);
        Subsystems.log.forEach(l -> say("  %s", l));
        Checks.that(r.startsWith("falhou e foi desfeito"), "falha depois de cobrar desfaz o pedido");
        Checks.equal(List.of("pagamento: estornou PAY-19990", "estoque: liberou 1× FONE-01"), Subsystems.log.subList(Subsystems.log.size() - 2, Subsystems.log.size()),
                "a compensação roda na ordem inversa: estorna, depois libera");
        Checks.equal(0, w.inventory().reservedUnits(), "nada fica reservado");
        say("  reservadas: %d. Cobrou, não conseguiu emitir nota, estornou e liberou: na ordem inversa.", w.inventory().reservedUnits());

        World w2 = World.fresh();
        w2.mailer().smtpDown = true;
        String r2 = new CheckoutFacade(w2).placeOrder(new CheckoutFacade.Order("CABO-02", 1, 4_990, GOOD, "Rua B, 20", "bia@x.com"));
        say("SMTP fora do ar:  %s", r2);
        Checks.that(r2.startsWith("ok BR") && w2.inventory().reservedUnits() == 1, "e-mail fora do ar não desfaz a venda");
        say("  %s", Subsystems.log.getLast());
        say("  Decidir que e-mail não desfaz venda é regra de negócio. Agora ela mora num lugar só.");
    }

    static void scenario4_modern() {
        title("Cenário 4 — Moderno: resultado selado e passos com compensação");
        World w = World.fresh();
        w.invoicing().sefazDown = true;
        Checkout checkout = new Checkout(w);
        List<Checkout.Outcome> outs = new ArrayList<>();
        for (String card : new String[]{GOOD, BAD}) {
            Checkout.Outcome out = checkout.place("FONE-01", 1, 19_990, card, "Rua A, 10");
            outs.add(out);
            String msg = switch (out) {          // exaustivo: um resultado novo obriga a tratar aqui
                case Checkout.Outcome.Placed p -> "pedido feito, rastreio " + p.tracking() + ", nota " + p.invoice();
                case Checkout.Outcome.Declined d -> "recusado: " + d.reason();
                case Checkout.Outcome.RolledBack r -> "falhou em [" + r.failedStep() + "], desfeitos: " + r.undone();
            };
            say("%s → %s", card, msg);
        }
        w.invoicing().sefazDown = false;
        Checks.that(outs.get(0) instanceof Checkout.Outcome.RolledBack rb && rb.undone().equals(List.of("frete", "pagamento", "estoque")),
                "moderno: a falha na nota desfaz os passos feitos, do último para o primeiro");
        Checks.that(outs.get(1) instanceof Checkout.Outcome.Declined, "moderno: cartão recusado é Declined");
        Checks.equal(0, w.inventory().reservedUnits(), "moderno: rollback e recusa não deixam estoque preso");
        Checkout.Outcome back = checkout.place("FONE-01", 1, 19_990, GOOD, "Rua A, 10");
        say("SEFAZ de volta → %s", back);
        Checks.that(back instanceof Checkout.Outcome.Placed && w.inventory().reservedUnits() == 1, "moderno: com a SEFAZ de volta, o pedido é feito");
    }
}
