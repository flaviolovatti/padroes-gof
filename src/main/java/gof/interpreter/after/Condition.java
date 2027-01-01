package gof.interpreter.after;

import gof.interpreter.Cart;

/**
 * A expressão abstrata do Interpreter: cada regra da gramática vira uma classe que sabe se interpretar.
 * O carrinho é o contexto.
 */
public interface Condition {

    boolean interpret(Cart cart);
}
