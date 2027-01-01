package gof;

import gof.abstractfactory.AbstractFactoryDemo;
import gof.adapter.AdapterDemo;
import gof.bridge.BridgeDemo;
import gof.builder.BuilderDemo;
import gof.chainofresponsibility.ChainOfResponsibilityDemo;
import gof.command.CommandDemo;
import gof.composite.CompositeDemo;
import gof.decorator.DecoratorDemo;
import gof.facade.FacadeDemo;
import gof.factorymethod.FactoryMethodDemo;
import gof.flyweight.FlyweightDemo;
import gof.interpreter.InterpreterDemo;
import gof.iterator.IteratorDemo;
import gof.mediator.MediatorDemo;
import gof.memento.MementoDemo;
import gof.mvvm.MvvmDemo;
import gof.observer.ObserverDemo;
import gof.prototype.PrototypeDemo;
import gof.proxy.ProxyDemo;
import gof.singleton.SingletonDemo;
import gof.state.StateDemo;
import gof.store.StoreDemo;
import gof.strategy.StrategyDemo;
import gof.templatemethod.TemplateMethodDemo;
import gof.visitor.VisitorDemo;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Ponto de entrada único para todos os exemplos, na ordem de estudo.
 *
 * <pre>
 *   Launcher            lista os exemplos
 *   Launcher 3          roda o exemplo pelo número
 *   Launcher mvvm       roda o exemplo pelo id
 * </pre>
 *
 * Os exemplos estão em cinco níveis, e cada nível usa o que o anterior construiu:
 * 1 criar objetos, 2 compor objetos, 3 decidir o comportamento, 4 conversar e percorrer, 5 a tela.
 * Cada exemplo traz as alternativas lado a lado num pacote só, e cada demo tem o seu próprio {@code main}
 * e pode ser rodada direto pela IDE.
 * Para adicionar um exemplo novo: crie o pacote com a classe {@code XxxDemo} e registre uma linha em {@link #EXAMPLES}.
 */
public final class Launcher {

    @FunctionalInterface
    interface Demo {
        void run(String[] args) throws Exception;
    }

    record Example(String number, String id, String title, String doc, Demo demo) {
    }

    static final List<Example> EXAMPLES = List.of(
            // Nível 1 · Criar objetos
            new Example("01", "factory-method", "Factory Method", "nivel-1/01-factory-method.html", FactoryMethodDemo::main),
            new Example("02", "abstract-factory", "Abstract Factory", "nivel-1/02-abstract-factory.html", AbstractFactoryDemo::main),
            new Example("03", "builder", "Builder", "nivel-1/03-builder.html", BuilderDemo::main),
            new Example("04", "prototype", "Prototype", "nivel-1/04-prototype.html", PrototypeDemo::main),
            new Example("05", "singleton", "Singleton", "nivel-1/05-singleton.html", SingletonDemo::main),
            // Nível 2 · Compor objetos
            new Example("06", "adapter", "Adapter", "nivel-2/06-adapter.html", AdapterDemo::main),
            new Example("07", "decorator", "Decorator", "nivel-2/07-decorator.html", DecoratorDemo::main),
            new Example("08", "proxy", "Proxy", "nivel-2/08-proxy.html", ProxyDemo::main),
            new Example("09", "composite", "Composite", "nivel-2/09-composite.html", CompositeDemo::main),
            new Example("10", "facade", "Facade", "nivel-2/10-facade.html", FacadeDemo::main),
            new Example("11", "bridge", "Bridge", "nivel-2/11-bridge.html", BridgeDemo::main),
            new Example("12", "flyweight", "Flyweight", "nivel-2/12-flyweight.html", FlyweightDemo::main),
            // Nível 3 · Decidir o comportamento
            new Example("13", "strategy", "Strategy", "nivel-3/13-strategy.html", StrategyDemo::main),
            new Example("14", "state", "State", "nivel-3/14-state.html", StateDemo::main),
            new Example("15", "command", "Command", "nivel-3/15-command.html", CommandDemo::main),
            new Example("16", "template-method", "Template Method", "nivel-3/16-template-method.html", TemplateMethodDemo::main),
            new Example("17", "chain-of-responsibility", "Chain of Responsibility", "nivel-3/17-chain-of-responsibility.html", ChainOfResponsibilityDemo::main),
            new Example("18", "memento", "Memento", "nivel-3/18-memento.html", MementoDemo::main),
            // Nível 4 · Conversar e percorrer
            new Example("19", "observer", "Observer", "nivel-4/19-observer.html", ObserverDemo::main),
            new Example("20", "mediator", "Mediator", "nivel-4/20-mediator.html", MediatorDemo::main),
            new Example("21", "iterator", "Iterator", "nivel-4/21-iterator.html", IteratorDemo::main),
            new Example("22", "visitor", "Visitor", "nivel-4/22-visitor.html", VisitorDemo::main),
            new Example("23", "interpreter", "Interpreter", "nivel-4/23-interpreter.html", InterpreterDemo::main),
            // Nível 5 · A tela
            new Example("24", "mvvm", "MVP e MVVM", "nivel-5/24-mvvm.html", MvvmDemo::main),
            new Example("25", "store-reducer", "Store e reducer (Flux e Redux)", "nivel-5/25-store-reducer.html", StoreDemo::main)
    );

    private Launcher() {
    }

    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            printList();
            return;
        }
        Optional<Example> found = find(args[0]);
        if (found.isEmpty()) {
            System.out.println("Exemplo não encontrado: " + args[0]);
            printList();
            System.exit(1);
        }
        Example e = found.get();
        System.out.printf("▶ %s %s  (página: docs/%s)%n", e.number(), e.title(), e.doc());
        e.demo().run(Arrays.copyOfRange(args, 1, args.length));
    }

    static Optional<Example> find(String key) {
        String k = key.toLowerCase();
        return EXAMPLES.stream()
                .filter(e -> e.number().equals(k) || e.id().equals(k) || String.valueOf(Integer.parseInt(e.number())).equals(k))
                .findFirst();
    }

    private static void printList() {
        System.out.println("Uso: Launcher <número|id>\n");
        for (Example e : EXAMPLES) {
            System.out.printf("  %s  %-20s %s%n", e.number(), e.id(), e.title());
        }
    }
}
