package gof.observer.modern;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Um barramento tipado: assina-se por classe de evento, e o handler já recebe o tipo certo, sem cast.
 * É o formato de {@code @EventListener} do Spring e do {@code EventBus} do Guava, sem reflexão.
 * Os handlers ficam numa lista única, na ordem em que assinaram, como no {@code EventPublisher} do after:
 * um mapa por classe entregaria na ordem do hash das classes, que muda de uma execução para outra.
 */
public final class EventBus<B> {

    private record Handler<B>(Class<? extends B> type, Consumer<? super B> consumer) {
    }

    private final List<Handler<B>> handlers = new CopyOnWriteArrayList<>();

    public <E extends B> AutoCloseable on(Class<E> type, Consumer<? super E> handler) {
        Handler<B> h = new Handler<>(type, event -> handler.accept(type.cast(event)));
        handlers.add(h);
        return () -> handlers.remove(h);
    }

    /** Assina todos os eventos da família, por exemplo para auditoria. */
    public AutoCloseable onAny(Class<B> base, Consumer<? super B> handler) {
        return on(base, handler);
    }

    public void publish(B event) {
        for (Handler<B> h : handlers) {
            if (h.type().isInstance(event)) h.consumer().accept(event);
        }
    }
}
