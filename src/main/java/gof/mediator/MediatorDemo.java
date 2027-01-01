package gof.mediator;

import static gof.common.Console.brl;
import static gof.common.Console.say;
import static gof.common.Console.section;
import static gof.common.Console.title;

import gof.mediator.Pricing.Payment;
import gof.mediator.after.CheckoutScreen;
import gof.mediator.after.Components;
import gof.mediator.after.Components.CouponField;
import gof.mediator.before.Widgets;
import gof.mediator.modern.Checkout;
import gof.mediator.modern.Checkout.Event;
import gof.common.Checks;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Demo do Mediator com a tela de checkout em 4 cenários.
 * Acompanhe a saída junto com docs/nivel-4/20-mediator.html.
 */
public class MediatorDemo {

    static final long SUBTOTAL = 48_900;          // R$ 489,00 em produtos
    static final String SP = "01310-100";
    static final String AC = "69900-000";

    public static void main(String[] args) {
        Locale.setDefault(Locale.forLanguageTag("pt-BR"));
        scenario1_before();
        scenario2_after();
        scenario3_newComponent();
        scenario4_modern();
    }

    static void scenario1_before() {
        title("Cenário 1 — Antes: cada componente avisa quem lembrou de avisar");
        Widgets.Screen s = Widgets.wire(SUBTOTAL);
        say("7 componentes, 16 referências diretas entre eles (Widgets.wire).");
        s.cep().type(SP);
        s.shipping().choose("SEDEX");
        s.payment().choose(Payment.CARTAO);
        print("CEP de SP, SEDEX, cartão", s);
        Checks.equal(SUBTOTAL + 3_490, s.summary().totals().total(), "antes: SP + SEDEX + cartão dá R$ 523,90");

        section("O cliente aplica o cupom FRETEGRATIS");
        s.coupon().apply("FRETEGRATIS");
        print("depois do cupom", s);
        Checks.equal(SUBTOTAL, s.summary().totals().total(), "antes: FRETEGRATIS zera o frete no resumo");
        Checks.equal(Pricing.installments(Payment.CARTAO, SUBTOTAL + 3_490), s.installments().text(),
                "antes: as parcelas ficam calculadas sobre o total antigo (o bug)");
        say("💥 Total %s, parcelas calculadas sobre %s: CouponField avisa o resumo e não as parcelas.",
                brl(s.summary().totals().total()), brl(SUBTOTAL + 3_490));

        section("O cliente troca o CEP para um endereço no Acre");
        s.cep().type(AC);
        print("depois do CEP novo", s);
        say("💥 O frete escolhido foi apagado, mas o botão continua habilitado: CepField avisa o frete,");
        say("   o frete avisa o resumo, e ninguém avisa o botão.");
        String click = s.button().click();
        say("   clique em finalizar → %s", click);
        Checks.that(s.shipping().selected() == null && s.button().enabled(), "antes: frete apagado e botão ainda habilitado (o bug)");
        Checks.equal("pedido criado: frete NENHUM, total R$ 489,00", click, "antes: o clique cria pedido sem frete");
    }

    static void scenario2_after() {
        title("Cenário 2 — Depois: os componentes só falam com o mediador");
        CheckoutScreen s = new CheckoutScreen(SUBTOTAL);
        say("7 componentes, 0 referências entre eles; cada um conhece só o CheckoutScreen.");
        s.cep.type(SP);
        s.shipping.choose("SEDEX");
        s.payment.choose(Payment.CARTAO);
        print("CEP de SP, SEDEX, cartão", s);
        Checks.equal(SUBTOTAL + 3_490, s.summary.totals().total(), "depois = antes no total com SP + SEDEX + cartão");
        Checks.equal("10x de R$ 52,39 sem juros", s.installments.text(), "depois = antes nas parcelas antes do cupom");
        consistent(s, "SP + SEDEX + cartão");
        s.coupon.apply("FRETEGRATIS");
        print("depois do cupom FRETEGRATIS", s);
        Checks.equal(SUBTOTAL, s.summary.totals().total(), "depois = antes no total com FRETEGRATIS");
        Checks.equal("10x de R$ 48,90 sem juros", s.installments.text(), "depois: as parcelas acompanham o cupom");
        consistent(s, "depois do cupom");
        s.cep.type(AC);
        print("depois do CEP do Acre", s);
        String click = s.placeOrder();
        say("   clique em finalizar → %s", click);
        Checks.that(s.shipping.selected() == null && !s.button.enabled(), "depois: CEP novo apaga o frete e desabilita o botão");
        Checks.equal("botão desabilitado: escolha o frete", click, "depois: sem frete não há pedido");
        consistent(s, "depois do CEP do Acre");
        s.shipping.choose("PAC");
        print("escolhendo PAC no Acre (o cupom zera o frete)", s);
        Checks.equal(SUBTOTAL, s.summary.totals().total(), "PAC no Acre com FRETEGRATIS: frete zerado");
        consistent(s, "PAC no Acre");
        Checks.that(noReferencesBetweenComponents(), "depois: nenhum componente tem campo de outro componente");
        say("Toda mudança passa por changed() e termina em refresh(): resumo, parcelas e botão juntos.");
    }

    static void scenario3_newComponent() {
        title("Cenário 3 — Um componente novo, um teste isolado e o risco do objeto-deus");
        section("Requisito novo: vale-presente");
        CheckoutScreen s = new CheckoutScreen(SUBTOTAL);
        s.cep.type(SP);
        s.shipping.choose("PAC");
        s.giftCard.apply(60_000);
        print("vale-presente de R$ 600,00 numa compra de R$ 508,90", s);
        String click = s.placeOrder();
        say("   clique em finalizar → %s", click);
        Checks.equal(SUBTOTAL + 1_990, s.summary.totals().giftCard(), "o vale usa só o que falta pagar");
        Checks.equal(0L, s.summary.totals().total(), "vale cobre tudo: total zero");
        Checks.equal("pedido criado: frete PAC, total R$ 0,00", click, "vale cobre tudo: finaliza sem forma de pagamento");
        say("Custo: GiftCardField (novo, só conhece o mediador) e três pontos no CheckoutScreen:");
        say("o campo, o valor no Pricing.totals() e a regra do botão (vale cobre tudo → pagamento dispensado).");
        say("No \"antes\", o vale precisaria de referências para resumo, parcelas e botão, e o botão e");
        say("o resumo precisariam de referência para ele: 5 referências novas, e cada uma uma chance de esquecer.");

        section("Testar um componente sem a tela");
        List<Object> calls = new ArrayList<>();
        CouponField coupon = new CouponField(calls::add);
        coupon.apply("DEZ");
        say("new CouponField(calls::add).apply(\"DEZ\") → o mediador recebeu %d aviso, de %s",
                calls.size(), calls.get(0).getClass().getSimpleName());
        Checks.equal(List.of(coupon), calls, "o componente avisa o mediador uma vez, passando a si mesmo");
        say("O mediador é uma interface funcional: no teste, uma lambda. Nenhum resumo, botão ou frete de verdade.");

        section("O mediador coordena, não calcula");
        say("CheckoutScreen.refresh() chama Pricing.totals() e Pricing.installments(). Se as regras de frete,");
        say("cupom e parcelas forem escritas dentro do mediador, ele vira o objeto-deus: tudo depende dele");
        say("e ele depende de tudo. O sinal é o mediador crescendo a cada regra de negócio, e não a cada componente.");
    }

    static void scenario4_modern() {
        title("Cenário 4 — Moderno: eventos selados, um reducer e a tela derivada do estado");
        List<Event> events = List.of(
                new Event.CepTyped(SP), new Event.ShippingChosen("SEDEX"), new Event.PaymentChosen(Payment.CARTAO),
                new Event.CouponApplied("FRETEGRATIS"), new Event.CepTyped(AC), new Event.ShippingChosen("PAC"),
                new Event.PaymentChosen(Payment.PIX));
        Checkout.State state = Checkout.State.initial();
        CheckoutScreen screen = new CheckoutScreen(SUBTOTAL);
        for (Event e : events) {
            state = Checkout.reduce(state, e);
            Checkout.View v = Checkout.view(state, SUBTOTAL);
            say("%-34s total %12s · %-30s · %s", e, brl(v.totals().total()), v.installments(),
                    v.canPlaceOrder() ? "pode finalizar" : "✗ " + v.hint());
            apply(screen, e);
            Checks.equal(screen.summary.totals(), v.totals(), "moderno = mediador nos totais depois de " + e);
            Checks.equal(screen.installments.text(), v.installments(), "moderno = mediador nas parcelas depois de " + e);
            Checks.equal(screen.button.enabled(), v.canPlaceOrder(), "moderno = mediador no botão depois de " + e);
        }
        Checks.equal(46_455L, Checkout.view(state, SUBTOTAL).totals().total(), "moderno: Pix dá 5% sobre R$ 489,00");
        Checkout.State replay = Checkout.State.initial();
        for (Event e : events) replay = Checkout.reduce(replay, e);
        Checks.equal(state, replay, "reaplicar os eventos reconstrói o mesmo estado");
        say("Resumo, parcelas e botão não são guardados: view(state) calcula tudo a cada evento.");
        say("Não há o que ficar desatualizado, e o switch sobre Event é exaustivo.");
        say("A lista de eventos é também um log: reaplicar os 7 eventos reconstrói a tela (como o Command do 04).");
    }

    /** A invariante do mediador: resumo, parcelas e botão sempre derivados do mesmo estado. */
    private static void consistent(CheckoutScreen s, String when) {
        Checks.equal(Pricing.installments(s.payment.payment(), s.summary.totals().total()), s.installments.text(),
                "depois: parcelas calculadas sobre o total atual (" + when + ")");
        boolean canOrder = Pricing.validCep(s.cep.cep()) && s.shipping.selected() != null
                && (s.summary.totals().total() == 0 || s.payment.payment() != null);
        Checks.equal(canOrder, s.button.enabled(), "depois: botão coerente com CEP, frete e pagamento (" + when + ")");
    }

    private static boolean noReferencesBetweenComponents() {
        List<Class<?>> components = List.of(Components.class.getDeclaredClasses());
        for (Class<?> c : components) {
            for (Field f : c.getDeclaredFields()) {
                if (components.contains(f.getType())) return false;
            }
        }
        return !components.isEmpty();
    }

    private static void apply(CheckoutScreen s, Event e) {
        switch (e) {
            case Event.CepTyped(String cep) -> s.cep.type(cep);
            case Event.ShippingChosen(String id) -> s.shipping.choose(id);
            case Event.CouponApplied(String code) -> s.coupon.apply(code);
            case Event.GiftCardApplied(long cents) -> s.giftCard.apply(cents);
            case Event.PaymentChosen(Payment p) -> s.payment.choose(p);
        }
    }

    private static void print(String label, Widgets.Screen s) {
        Pricing.Totals t = s.summary().totals();
        say("%s:", label);
        say("    frete: %-26s total: %12s   parcelas: %-26s botão: %s", s.shipping().options().isEmpty() ? "-" :
                        s.shipping().selected() == null ? "(não escolhido)" : s.shipping().selected().toString(),
                brl(t.total()), s.installments().text(), s.button().enabled() ? "habilitado" : "desabilitado");
    }

    private static void print(String label, CheckoutScreen s) {
        Pricing.Totals t = s.summary.totals();
        say("%s:", label);
        say("    frete: %-26s total: %12s   parcelas: %-26s botão: %s",
                s.shipping.selected() == null ? "(não escolhido)" : s.shipping.selected().toString(),
                brl(t.total()), s.installments.text(), s.button.enabled() ? "habilitado" : "desabilitado (" + s.button.hint() + ")");
    }
}
