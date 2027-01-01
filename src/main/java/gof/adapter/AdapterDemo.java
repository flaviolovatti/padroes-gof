package gof.adapter;

import static gof.common.Console.brl;
import static gof.common.Console.say;
import static gof.common.Console.section;
import static gof.common.Console.title;

import gof.common.Checks;

import gof.adapter.after.CheckoutService;
import gof.adapter.after.LegacyBankAdapter;
import gof.adapter.after.PagFacilAdapter;
import gof.adapter.modern.Adapters;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Demo do Adapter com gateways de pagamento em 4 cenários.
 * Acompanhe a saída junto com docs/nivel-2/06-adapter.html.
 */
public class AdapterDemo {

    public static void main(String[] args) {
        Locale.setDefault(Locale.forLanguageTag("pt-BR"));
        scenario1_before();
        scenario2_after();
        scenario3_contract();
        scenario4_modern();
    }

    static void scenario1_before() {
        title("Cenário 1 — Antes: o checkout fala a língua de cada SDK");
        var sdk = new ThirdParty.PagFacilSdk();
        var svc = new gof.adapter.before.CheckoutService("pagfacil", sdk, new ThirdParty.LegacyBankClient());
        int lost = 0;
        List<String> examples = new ArrayList<>();
        for (long cents = 1; cents <= 10_000; cents++) {
            sdk.seen.clear();
            svc.pay("P-" + cents, cents, "tok_4242");
            if (sdk.lastChargedCents != cents) {
                lost++;
                if (examples.size() < 4) examples.add(brl(cents) + " → cobrou " + brl(sdk.lastChargedCents));
            }
        }
        say("Valores de R$ 0,01 a R$ 100,00 cobrados via cents / 100.0: %,d de 10.000 saíram com 1 centavo a menos", lost);
        examples.forEach(e -> say("  %s", e));
        Checks.that(lost > 0, "antes: cents / 100.0 perde centavo em parte dos valores");
        String raw = svc.pay("P-x", 5_000, "tok_0000");
        say("Resposta para o cliente com saldo insuficiente: \"%s\"  ← código do terceiro no domínio", raw);
        Checks.equal("RECUSADO: 51", raw, "antes: o código do terceiro chega ao domínio");
        sdk.down = true;
        boolean escaped = false;
        try {
            svc.pay("P-y", 5_000, "tok_4242");
        } catch (RuntimeException e) {
            escaped = true;
            say("PagFácil fora do ar: 💥 %s escapa do checkout como erro 500", e.getCause().getClass().getSimpleName());
        }
        Checks.that(escaped, "antes: a exceção do SDK escapa do checkout");
    }

    static void scenario2_after() {
        title("Cenário 2 — Depois: um adaptador por SDK, o checkout só conhece PaymentGateway");
        var sdk = new ThirdParty.PagFacilSdk();
        var legacy = new ThirdParty.LegacyBankClient();
        for (PaymentGateway g : List.of(new PagFacilAdapter(sdk), new LegacyBankAdapter(legacy))) {
            CheckoutService svc = new CheckoutService(g);
            say("%s", g.name());
            String ok = svc.pay("P-1", 1_999, "tok_4242");
            say("  R$ 19,99, cartão bom:     %s", ok);
            String no = svc.pay("P-2", 5_000, "tok_0000");
            say("  R$ 50,00, sem saldo:      %s", no);
            Checks.that(ok.startsWith("PAGO ("), "depois: " + g.name() + " aprova o cartão bom");
            Checks.equal("RECUSADO: saldo insuficiente", no, "depois: " + g.name() + " traduz a recusa para o domínio");
        }
        sdk.down = true;
        String down = new CheckoutService(new PagFacilAdapter(sdk)).pay("P-3", 1_000, "tok_4242");
        say("PagFácil fora do ar:        %s", down);
        Checks.that(down.startsWith("TENTE MAIS TARDE"), "depois: a falha do SDK vira resposta do domínio, sem exceção");

        section("A conversão de unidade, agora num lugar só");
        var sdk2 = new ThirdParty.PagFacilSdk();
        PaymentGateway pf = new PagFacilAdapter(sdk2);
        int lost = 0;
        for (long cents = 1; cents <= 10_000; cents++) {
            pf.charge(cents, "tok_4242", "K-" + cents);
            if (sdk2.lastChargedCents != cents) lost++;
        }
        say("Os mesmos 10.000 valores pelo adaptador: %d com centavo perdido", lost);
        Checks.equal(0, lost, "o adaptador converte a unidade sem perder centavo");
    }

    static void scenario3_contract() {
        title("Cenário 3 — Um teste de contrato para todos os adaptadores");
        say("O mesmo teste roda contra cada implementação de PaymentGateway:");
        for (PaymentGateway g : List.of(new PagFacilAdapter(new ThirdParty.PagFacilSdk()), new LegacyBankAdapter(new ThirdParty.LegacyBankClient()))) {
            boolean approves = g.charge(1_999, "tok_4242", "C-1") instanceof PaymentGateway.Result.Approved;
            boolean declines = g.charge(1_999, "tok_0000", "C-2") instanceof PaymentGateway.Result.Declined d && d.reason().equals("saldo insuficiente");
            say("  %-13s aprova cartão bom: %-5s  recusa sem saldo com motivo traduzido: %s", g.name(), approves, declines);
            Checks.that(approves && declines, "o adaptador " + g.name() + " passa no teste de contrato");
        }
        say("Gateway novo = adaptador novo + passar neste teste. O checkout não muda.");
    }

    static void scenario4_modern() {
        title("Cenário 4 — Moderno: adaptador de um método é uma lambda");
        Adapters.FreightQuote quote = Adapters.adapt(new Adapters.TransportadoraApi());
        say("API da transportadora: cotacao(10.0, \"01310-100\") = \"%s\"", new Adapters.TransportadoraApi().cotacao(10.0, "01310-100"));
        say("Pelo adaptador:        cents(\"01310-100\", 10.0) = %d (%s)", quote.cents("01310-100", 10.0), brl(quote.cents("01310-100", 10.0)));

        String raw = new Adapters.TransportadoraApi().cotacao(10.0, "01310-100");
        Checks.equal(new java.math.BigDecimal(raw.replace(',', '.')).movePointRight(2).longValueExact(), quote.cents("01310-100", 10.0),
                "o adaptador devolve em centavos o mesmo valor que a API devolve em texto");

        section("Adaptadores que o JDK já traz");
        AtomicInteger seq = new AtomicInteger();
        var it = Adapters.iteratorOf(() -> "PED-" + seq.incrementAndGet(), 3);
        List<String> ids = new ArrayList<>();
        it.forEachRemaining(ids::add);
        say("Supplier → Iterator:              %s", ids);
        Checks.equal(List.of("PED-1", "PED-2", "PED-3"), ids, "Supplier → Iterator para depois de 3 elementos");
        say("Enumeration → List (+ Comparator): %s", Adapters.jdkExamples(Collections.enumeration(List.of("sedex", "pac", "retirada"))));
        say("Também: Arrays.asList (array → List), InputStreamReader (bytes → chars), Executors.callable (Runnable → Callable).");
    }
}
