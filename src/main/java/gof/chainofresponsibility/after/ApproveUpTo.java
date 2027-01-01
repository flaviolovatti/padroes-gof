package gof.chainofresponsibility.after;

import static gof.common.Console.brl;

import gof.chainofresponsibility.RefundRequest;

import java.util.Optional;

/**
 * Um nível de alçada: aprova até um limite e passa o resto adiante.
 * Automático, atendente, supervisor e gerente da loja são instâncias desta classe com limites diferentes.
 */
public final class ApproveUpTo extends RefundHandler {

    private final String name;
    private final long limitCents;

    public ApproveUpTo(String name, long limitCents) {
        this.name = name;
        this.limitCents = limitCents;
    }

    @Override public String name() { return name; }

    @Override
    protected Optional<Decision> decide(RefundRequest r) {
        return r.amountCents() <= limitCents
                ? Optional.of(Decision.approve(name, "até " + brl(limitCents)))
                : Optional.empty();
    }
}
