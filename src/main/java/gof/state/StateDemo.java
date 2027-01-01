package gof.state;

import static gof.common.Console.say;
import static gof.common.Console.section;
import static gof.common.Console.title;

import gof.common.Checks;

import gof.state.after.Order;
import gof.state.after.States;
import gof.state.modern.OrderStatus;
import gof.state.modern.OrderStatus.Event;

import java.util.List;
import java.util.Locale;

/**
 * Demo do State com o ciclo de vida de um pedido em 4 cenários.
 * Acompanhe a saída junto com docs/nivel-3/14-state.html.
 */
public class StateDemo {

    public static void main(String[] args) {
        Locale.setDefault(Locale.forLanguageTag("pt-BR"));
        scenario1_before();
        scenario2_after();
        scenario3_newRequirement();
        scenario4_modern();
    }

    static void scenario1_before() {
        title("Cenário 1 — Antes: enum + ifs em cada método");
        var o = new gof.state.before.Order();
        o.pay("PAY-77");
        o.ship("BR555");
        say("pedido %s, rastreio %s", o.status(), o.trackingCode());
        o.cancel("cliente desistiu");
        say("cancel() no pedido ENVIADO foi aceito → status %s", o.status());
        o.effects.forEach(e -> say("  efeito: %s", e));
        Checks.that(o.effects.contains("estorno de PAY-77"), "antes: o cancel() aceito num pedido enviado estorna o pagamento");
        say("💥 O produto está no caminhão e o dinheiro já voltou. O if de cancel() esqueceu um estado.");
    }

    static void scenario2_after() {
        title("Cenário 2 — Depois: um objeto por estado, o contexto só delega");
        Order o = new Order();
        o.onTransition(t -> say("  %s", t));
        o.pay("PAY-77");
        o.ship("BR555");
        var b = new gof.state.before.Order();
        b.pay("PAY-77");
        b.ship("BR555");
        Checks.equal(b.effects, o.effects(), "depois = antes no caminho válido: pagar e enviar têm os mesmos efeitos");
        boolean refused = false;
        try {
            o.cancel("cliente desistiu");
        } catch (IllegalStateException e) {
            refused = true;
            say("  ✗ %s   (Shipped não sobrescreve cancel: a recusa é o padrão)", e.getMessage());
        }
        Checks.that(refused, "depois: cancelar um pedido enviado é recusado");
        Checks.that(o.state() instanceof States.Shipped, "a recusa não muda o estado");
        o.deliver();
        say("estado final: %s", o.state());
        Checks.equal(new States.Delivered("PAY-77"), o.state(), "o pedido segue e é entregue");
        Checks.that(o.effects().stream().noneMatch(x -> x.startsWith("estorno")), "depois: nenhum estorno de pedido em trânsito");
        Checks.equal(List.of("NOVO --pay--> PAGO", "PAGO --ship--> ENVIADO", "ENVIADO --deliver--> ENTREGUE"), o.transitions(), "só as transições válidas ficam registradas");
        o.effects().forEach(e -> say("  efeito: %s", e));

        section("Cancelar em cada estado: a mesma ação, comportamentos diferentes");
        for (String until : List.of("NOVO", "PAGO")) {
            Order x = new Order();
            if (until.equals("PAGO")) x.pay("PAY-88");
            x.cancel("estoque acabou");
            say("cancel() em %-5s → %s", until, x.effects());
            var y = new gof.state.before.Order();
            if (until.equals("PAGO")) y.pay("PAY-88");
            y.cancel("estoque acabou");
            if (until.equals("PAGO")) Checks.equal(y.effects, x.effects(), "depois = antes ao cancelar um pedido pago");
            else Checks.that(x.effects().stream().noneMatch(f -> f.startsWith("estorno")), "cancelar um pedido novo não estorna nada");
            Checks.equal(States.CANCELLED, x.state(), "cancel() em " + until + " termina cancelado");
        }
    }

    static void scenario3_newRequirement() {
        title("Cenário 3 — Requisito novo: devolução depois de entregue");
        Order o = new Order();
        o.onTransition(t -> say("  %s", t));
        o.pay("PAY-99");
        o.ship("BR777");
        o.deliver();
        o.requestReturn("tamanho errado");
        o.deliver();
        Checks.equal(States.CANCELLED, o.state(), "devolução recebida termina cancelada");
        Checks.equal("produto recebido de volta; estorno de PAY-99", o.effects().getLast(), "o estorno só vem quando o produto volta");
        Checks.equal(5, o.transitions().size(), "pagar, enviar, entregar, pedir devolução e receber de volta");
        o.effects().forEach(e -> say("  efeito: %s", e));
        say("Mudou: 1 record novo (Returning) e 1 método em Delivered. Os outros estados nem foram abertos.");
        say("No 'antes', seriam 5 métodos a revisar, mais um valor no enum e um if em cada um.");
    }

    static void scenario4_modern() {
        title("Cenário 4 — Moderno: estados selados e a tabela de transição num switch");
        OrderStatus s = new OrderStatus.Created();
        for (Event e : List.of(new Event.Pay("PAY-11"), new Event.Ship("BR111"), new Event.Cancel("arrependimento"))) {
            try {
                OrderStatus next = OrderStatus.next(s, e);
                say("%-38s + %-30s → %s", s, e, next);
                s = next;
            } catch (IllegalStateException ex) {
                say("%-38s + %-30s → ✗ %s", s, e, ex.getMessage());
                Checks.that(s instanceof OrderStatus.Shipped && e instanceof Event.Cancel, "moderno: só Shipped + Cancel é inválida aqui");
            }
            say("   cliente vê: %s", OrderStatus.customerMessage(s));
        }
        Checks.equal(new OrderStatus.Shipped("PAY-11", "BR111"), s, "moderno: a transição inválida mantém o estado");
        say("Repare: trackingCode só existe em Shipped. Não há campo null esperando o estado certo.");
    }
}
