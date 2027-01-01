package gof.adapter.after;

import gof.adapter.PaymentGateway;
import gof.adapter.ThirdParty;

import java.util.Map;

/** O segundo adaptador. Mesmo alvo, tradução completamente diferente. */
public final class LegacyBankAdapter implements PaymentGateway {

    private final ThirdParty.LegacyBankClient client;

    public LegacyBankAdapter(ThirdParty.LegacyBankClient client) {
        this.client = client;
    }

    @Override public String name() { return "Banco legado"; }

    @Override
    public Result charge(long cents, String cardToken, String idempotencyKey) {
        Map<String, String> r = client.executeSale(Map.of(
                "AMOUNT_CENTS", Long.toString(cents), "CARD", cardToken, "REF", idempotencyKey));
        return switch (r.get("STATUS")) {
            case "OK" -> new Result.Approved(r.get("NSU"));
            case "REJ" -> new Result.Declined(r.get("MSG").equals("INSUFFICIENT_FUNDS") ? "saldo insuficiente" : r.get("MSG"));
            default -> new Result.Unavailable("status inesperado: " + r.get("STATUS"));
        };
    }
}
