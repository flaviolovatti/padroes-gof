package gof.store;

import static gof.common.Console.say;
import static gof.common.Console.title;

import gof.common.Checks;
import gof.store.after.Store;
import gof.store.before.ListaMutavel;
import gof.store.modern.Tarefas;
import gof.store.modern.Tarefas.Acao;
import gof.store.modern.Tarefas.Estado;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Demo de Store e reducer (Flux/Redux) com uma lista de tarefas, em 4 cenários.
 * Acompanhe a saída junto com docs/nivel-5/25-store-reducer.html.
 */
public class StoreDemo {

    public static void main(String[] args) {
        Locale.setDefault(Locale.forLanguageTag("pt-BR"));
        scenario1_before();
        scenario2_after();
        scenario3_modern();
        scenario4_replay();
    }

    static void scenario1_before() {
        title("Cenário 1 — Antes: uma lista mutável compartilhada");
        var lista = new ListaMutavel();
        lista.adicionar("Comprar café");
        lista.adicionar("Pagar boleto");
        lista.remover(1);
        lista.adicionar("Ligar para o banco");
        lista.tarefas.forEach(t -> say("id %d %s", t.id, t));
        Checks.equal(List.of(2, 2), lista.tarefas.stream().map(t -> t.id).toList(), "antes: depois de remover, o id 2 se repete");
        say("ids repetidos: duas tarefas com id 2. concluir(2) marca as duas.");
        lista.concluir(2);
        lista.tarefas.forEach(t -> say("id %d %s", t.id, t));
        Checks.that(lista.tarefas.stream().allMatch(t -> t.feita), "antes: concluir(2) marca as duas tarefas");
        Estado mesmo = new Estado(List.of(), 1);
        for (Acao a : List.<Acao>of(new Acao.Adicionar("Comprar café"), new Acao.Adicionar("Pagar boleto"), new Acao.Remover(1),
                new Acao.Adicionar("Ligar para o banco"), new Acao.Concluir(2))) {
            mesmo = Tarefas.reduzir(mesmo, a);
        }
        Checks.equal(List.of(new Tarefas.Tarefa(2, "Pagar boleto", true), new Tarefas.Tarefa(3, "Ligar para o banco", false)), mesmo.tarefas(),
                "reducer: as mesmas ações dão ids únicos e concluir(2) marca só uma");
        say("e não há como saber que ação levou a este estado, nem como desfazer.");
    }

    static void scenario2_after() {
        title("Cenário 2 — Depois: um Store genérico com um reducer puro");
        Store<Integer, String> contador = new Store<>(0, (n, acao) -> switch (acao) {
            case "mais" -> n + 1;
            case "menos" -> n - 1;
            default -> n;
        });
        List<Integer> emitidos = new ArrayList<>();
        contador.inscrever(n -> {
            emitidos.add(n);
            say("estado → %d", n);
        });
        contador.despachar("mais");
        contador.despachar("mais");
        contador.despachar("menos");
        Checks.equal(List.of(1, 2, 1), emitidos, "store: cada ação despachada emite o estado novo");
        Checks.equal(1, contador.estado(), "store: o estado final é o do último reducer");
        say("o reducer é uma função (estado, ação) → estado: testável sem Store e sem tela.");
    }

    static void scenario3_modern() {
        title("Cenário 3 — Java moderno: ações seladas, estado imutável, middleware e histórico");
        var loja = new Tarefas.Loja();
        List<Acao> vistas = new ArrayList<>();
        loja.usar(proximo -> acao -> {
            vistas.add(acao);
            say("→ ação %s", acao);
            proximo.accept(acao);
        });
        loja.despachar(new Acao.Adicionar("Comprar café"));
        loja.despachar(new Acao.Adicionar("Pagar boleto"));
        loja.despachar(new Acao.Concluir(1));
        loja.despachar(new Acao.Remover(2));
        Checks.equal(4, vistas.size(), "middleware: vê as 4 ações despachadas");
        var cafeFeito = new Tarefas.Tarefa(1, "Comprar café", true);
        var cafe = new Tarefas.Tarefa(1, "Comprar café", false);
        var boleto = new Tarefas.Tarefa(2, "Pagar boleto", false);
        var finalEstado = loja.estado();
        say("estado: %s", loja.estado().tarefas());
        Checks.equal(List.of(cafeFeito), loja.estado().tarefas(), "moderno: concluir 1 e remover 2 deixam só o café feito");
        Checks.that(loja.voltar(), "histórico: dá para voltar");
        say("voltar:  %s", loja.estado().tarefas());
        Checks.equal(List.of(cafeFeito, boleto), loja.estado().tarefas(), "histórico: voltar desfaz a remoção");
        loja.voltar();
        say("voltar:  %s", loja.estado().tarefas());
        Checks.equal(List.of(cafe, boleto), loja.estado().tarefas(), "histórico: voltar de novo desfaz a conclusão");
        loja.avancar();
        say("avançar: %s", loja.estado().tarefas());
        Checks.equal(List.of(cafeFeito, boleto), loja.estado().tarefas(), "histórico: avançar refaz a conclusão");
        Checks.equal(List.of(cafeFeito), finalEstado.tarefas(), "estado imutável: voltar e avançar não alteram estados antigos");
    }

    static void scenario4_replay() {
        title("Cenário 4 — O registro de ações reproduz o estado (e o bug de um usuário)");
        var loja = new Tarefas.Loja();
        loja.despachar(new Acao.Adicionar("A"));
        loja.despachar(new Acao.Adicionar("B"));
        loja.voltar();                                   // o usuário desfaz o B antes de seguir
        loja.despachar(new Acao.Adicionar("C"));
        loja.despachar(new Acao.Remover(1));
        List<Acao> registro = loja.registro();
        say("registro de %d ações: %s", registro.size(), registro);
        Checks.equal(List.of(new Acao.Adicionar("A"), new Acao.Adicionar("C"), new Acao.Remover(1)), registro,
                "replay: a ação desfeita (B) sai do registro");
        Estado refeito = new Estado(List.of(), 1);
        for (Acao a : registro) refeito = Tarefas.reduzir(refeito, a);
        say("estado refeito do zero: %s", refeito.tarefas());
        say("idêntico ao da loja: %s", refeito.equals(loja.estado()));
        Checks.equal(loja.estado(), refeito, "replay: reduzir o registro do zero reproduz o estado da loja");
        Checks.equal(List.of(new Tarefas.Tarefa(2, "C", false)), refeito.tarefas(), "replay: sobra só a tarefa C, com id 2");
        say("o B desfeito saiu do registro junto com o futuro do histórico: se ficasse, o replay traria uma tarefa a mais.");
    }
}
