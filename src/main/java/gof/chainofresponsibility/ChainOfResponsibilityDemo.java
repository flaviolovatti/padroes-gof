package gof.chainofresponsibility;

import static gof.common.Console.brl;
import static gof.common.Console.say;
import static gof.common.Console.section;
import static gof.common.Console.title;

import gof.common.Checks;

import gof.chainofresponsibility.after.ApproveUpTo;
import gof.chainofresponsibility.after.Decision;
import gof.chainofresponsibility.after.Finance;
import gof.chainofresponsibility.after.RefundChain;
import gof.chainofresponsibility.after.RegionalManager;
import gof.chainofresponsibility.after.VipAutoApproval;
import gof.chainofresponsibility.before.RefundPolicy;
import gof.chainofresponsibility.modern.Refunds;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Demo do Chain of Responsibility com aprovação de reembolsos em 4 cenários.
 * Acompanhe a saída junto com docs/nivel-3/17-chain-of-responsibility.html.
 */
public class ChainOfResponsibilityDemo {

    public static void main(String[] args) {
        Locale.setDefault(Locale.forLanguageTag("pt-BR"));
        scenario1_before();
        scenario2_after();
        scenario3_pitfalls();
        scenario4_modern();
    }

    static void scenario1_before() {
        title("Cenário 1 — Antes: uma cascata de ifs, a regra VIP no topo");
        RefundPolicy policy = new RefundPolicy();
        for (RefundRequest r : Requests.ALL) {
            RefundPolicy.Decision d = policy.decide(r);
            say("%s %-6s %-8s %12s  %-11s → %s", d.approved() ? "✓" : "✗", r.customer(), r.tier(), brl(r.amountCents()),
                    flags(r), d.by() + ": " + d.note());
        }
        Checks.that(policy.decide(Requests.DIEGO).approved(), "antes: o if do VIP aprova a conta marcada");
        say("💥 Diego tem a conta marcada pelo antifraude e recebeu %s automaticamente:", brl(Requests.DIEGO.amountCents()));
        say("   o if do VIP vem antes do if do antifraude. Hugo (não VIP) foi barrado, Diego (VIP) não.");
        say("   Nada no método diz que a ordem dos ifs é uma regra de negócio.");
    }

    static void scenario2_after() {
        title("Cenário 2 — Depois: um elo por regra, antifraude sempre na frente");
        RefundChain app = RefundChain.guarded(
                new VipAutoApproval(),
                new ApproveUpTo("automático", 10_000),
                new ApproveUpTo("atendente", 50_000),
                new ApproveUpTo("supervisor", 200_000),
                new Finance());
        say("RefundChain.guarded(...) põe um FraudGuard novo na frente: quem monta a corrente não escolhe essa posição.");
        RefundPolicy policy = new RefundPolicy();
        for (RefundRequest r : Requests.ALL) {
            RefundChain.Result res = app.process(r);
            print(r, res);
            Checks.equal("antifraude", res.path().getFirst(), "o antifraude é sempre o primeiro elo");
            Checks.equal(res.decision().by(), res.path().getLast(), "quem decide é o último elo do caminho");
            RefundPolicy.Decision old = policy.decide(r);
            if (r == Requests.DIEGO) {
                Checks.that(res.decision().kind() == Decision.Kind.RECUSADO && res.decision().by().equals("antifraude"), "depois: a conta marcada é recusada no primeiro elo");
            } else {
                Checks.equal(old.approved(), res.decision().kind() == Decision.Kind.APROVADO, "depois = antes na decisão de " + r.customer());
                Checks.equal(old.by(), res.decision().by(), "depois = antes em quem decide o pedido de " + r.customer());
            }
        }
        say("Diego agora é recusado no primeiro elo. A regra VIP foi um arquivo novo (VipAutoApproval.java).");
        say("O caminho mostra por quais elos o pedido passou: o \"antes\" só dizia quem decidiu.");
    }

    static void scenario3_pitfalls() {
        title("Cenário 3 — Correntes por canal, e as armadilhas do next");
        section("O balcão da loja reaproveita os elos com outra configuração");
        RefundChain store = RefundChain.guarded(new ApproveUpTo("gerente da loja", 30_000), new ApproveUpTo("supervisor", 200_000), new RegionalManager());
        for (RefundRequest r : List.of(Requests.ANA, Requests.BRUNO, Requests.FABIO)) print(r, store.process(r));
        say("Mesmas classes, outra ordem e outros limites. Nenhum if novo, nenhuma cópia do método.");

        section("Armadilha 1: a mesma instância em duas correntes");
        ApproveUpTo sharedSupervisor = new ApproveUpTo("supervisor", 200_000);
        RefundChain app = RefundChain.guarded(new VipAutoApproval(), new ApproveUpTo("automático", 10_000),
                new ApproveUpTo("atendente", 50_000), sharedSupervisor, new Finance());
        say("Antes de montar a corrente do balcão, no app:");
        RefundChain.Result first = app.process(Requests.FABIO);
        print(Requests.FABIO, first);
        RefundChain.guarded(new ApproveUpTo("gerente da loja", 30_000), sharedSupervisor, new RegionalManager());
        say("Depois de montar o balcão com o mesmo objeto supervisor, no app:");
        RefundChain.Result second = app.process(Requests.FABIO);
        print(Requests.FABIO, second);
        Checks.equal("financeiro", first.decision().by(), "antes de compartilhar, o app manda o Fábio ao financeiro");
        Checks.equal("gerente regional", second.decision().by(), "compartilhar o elo sobrescreve o next da corrente do app");
        say("💥 O pedido do app foi decidido pelo gerente regional do balcão: Fábio queria o dinheiro e recebeu vale-troca.");
        say("   Um objeto tem um next só; a segunda corrente sobrescreveu o da primeira. Elo com next não se compartilha.");

        section("Armadilha 2: a corrente sem um último elo que sempre decide");
        RefundChain noFinance = RefundChain.guarded(new ApproveUpTo("automático", 10_000), new ApproveUpTo("atendente", 50_000));
        RefundChain.Result fell = noFinance.process(Requests.ELISA);
        print(Requests.ELISA, fell);
        Checks.equal(Decision.Kind.SEM_DECISAO, fell.decision().kind(), "sem elo final, o pedido termina sem decisão explícita");
        say("Sem um elo final, o pedido cai do fim da corrente. Aqui isso é uma decisão explícita (SEM_DECISAO),");
        say("e não um null que alguém vai tratar como \"aprovado\" ou esquecer numa fila.");
    }

    static void scenario4_modern() {
        title("Cenário 4 — Moderno: a corrente como lista imutável, a decisão como tipo selado");
        Refunds.Rule supervisor = Refunds.approveUpTo("supervisor", 200_000);
        Refunds.Chain app = Refunds.Chain.guarded(Refunds.approveUpTo("automático", 10_000), Refunds.approveUpTo("atendente", 50_000), supervisor, Refunds.FINANCE);
        Refunds.Chain withVip = app.insertBefore("automático", Refunds.VIP);
        Refunds.Chain store = Refunds.Chain.guarded(Refunds.approveUpTo("gerente da loja", 30_000), supervisor,
                new Refunds.Rule("gerente regional", r -> Optional.of(new Refunds.Decision.Approved("gerente regional", "como vale-troca"))));
        say("insertBefore(\"automático\", VIP) devolve uma corrente nova; a original continua sem a regra VIP.");
        for (RefundRequest r : List.of(Requests.CARLA, Requests.DIEGO, Requests.FABIO)) {
            say("%s, %s:", r.customer(), brl(r.amountCents()));
            say("  sem VIP: %s", String.join(" → ", app.process(r).path()));
            say("  com VIP: %s", String.join(" → ", withVip.process(r).path()));
            say("  cliente lê: %s", Refunds.customerMessage(withVip.process(r).decision()));
        }
        RefundChain classic = RefundChain.guarded(new VipAutoApproval(), new ApproveUpTo("automático", 10_000),
                new ApproveUpTo("atendente", 50_000), new ApproveUpTo("supervisor", 200_000), new Finance());
        for (RefundRequest r : Requests.ALL) {
            Checks.equal(classic.process(r).path(), withVip.process(r).path(), "moderno = clássico no caminho de " + r.customer());
            Checks.that(!app.process(r).path().contains("VIP automático"), "insertBefore() não muda a corrente original");
        }
        say("O mesmo supervisor está no app e no balcão, e Fábio no app continua no financeiro:");
        say("  app:    %s", String.join(" → ", withVip.process(Requests.FABIO).path()));
        say("  balcão: %s", String.join(" → ", store.process(Requests.FABIO).path()));
        Checks.equal("financeiro", withVip.process(Requests.FABIO).path().getLast(), "moderno: a regra compartilhada não muda o app");
        Checks.equal("gerente regional", store.process(Requests.FABIO).path().getLast(), "moderno: o balcão termina no gerente regional");
        say("Sem next, não há o que sobrescrever. E o switch de customerMessage é exaustivo sobre a decisão selada.");
    }

    private static String flags(RefundRequest r) {
        StringBuilder s = new StringBuilder();
        if (r.flagged()) s.append("fraude ");
        if (r.refundsLast30d() >= 3) s.append(r.refundsLast30d()).append("×30d ");
        if (!r.hasInvoice()) s.append("sem NF");
        return s.toString().trim();
    }

    private static void print(RefundRequest r, RefundChain.Result res) {
        Decision d = res.decision();
        String mark = switch (d.kind()) { case APROVADO -> "✓"; case RECUSADO -> "✗"; case SEM_DECISAO -> "?"; };
        say("%s %-6s %12s  %-11s %s", mark, r.customer(), brl(r.amountCents()), flags(r), String.join(" → ", res.path()));
        say("                                      %s: %s", d.by(), d.note());
    }
}
