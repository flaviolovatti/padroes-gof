package gof.mvvm;

import static gof.common.Console.brl;
import static gof.common.Console.say;
import static gof.common.Console.title;

import gof.common.Checks;
import gof.mvvm.after.CarrinhoPresenter;
import gof.mvvm.before.TelaCarrinhoLegada;
import gof.mvvm.modern.CarrinhoViewModel;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Demo de MVP e MVVM com um carrinho de compras e duas regiões de tela, em 4 cenários.
 * Acompanhe a saída junto com docs/nivel-5/24-mvvm.html.
 */
public class MvvmDemo {

    public static void main(String[] args) {
        Locale.setDefault(Locale.forLanguageTag("pt-BR"));
        scenario1_before();
        scenario2_presenter();
        scenario3_viewModel();
        scenario4_testWithoutUi();
    }

    static void scenario1_before() {
        title("Cenário 1 — Antes: a tela calcula e esquece de atualizar a outra região");
        var tela = new TelaCarrinhoLegada();
        tela.aoMudarQuantidade(3);
        say("principal: %s", tela.textoTotal);
        say("mini:      %s   ← parou em 1 item", tela.textoMini);
        Checks.equal("Total: " + brl(7_500), tela.textoTotal, "antes: a região principal mostra 3 × R$ 25,00");
        Checks.equal("1 item · " + brl(2_500), tela.textoMini, "antes: o mini-carrinho fica desatualizado em 1 item");
        tela.aoAplicarCupom("BEMVINDO");
        say("depois do cupom: %s | %s", tela.textoTotal, tela.textoMini);
        Checks.equal(List.of("Total: " + brl(6_750), "3 itens · " + brl(6_750)), List.of(tela.textoTotal, tela.textoMini),
                "antes: com BEMVINDO o total é R$ 67,50");
        say("a regra do desconto mora na tela: para testá-la é preciso uma tela, e o outro canal de venda a reescreve.");
    }

    static void scenario2_presenter() {
        title("Cenário 2 — MVP: o Presenter decide, a Tela só mostra");
        List<String> log = new ArrayList<>();
        var presenter = new CarrinhoPresenter(new CarrinhoPresenter.Tela() {
            public void mostrarTotal(String t) {
                log.add("total=" + t);
            }

            public void mostrarMini(String t) {
                log.add("mini=" + t);
            }

            public void mostrarErro(String t) {
                log.add("erro=" + t);
            }
        });
        presenter.aoMudarQuantidade(3);
        presenter.aoAplicarCupom("INVENTADO");
        presenter.aoAplicarCupom("FRETE5");
        log.forEach(l -> say("%s", l));
        Checks.equal(List.of("total=Total: " + brl(2_500), "mini=1 item · " + brl(2_500), "total=Total: " + brl(7_500), "mini=3 itens · " + brl(7_500),
                        "erro=Cupom inválido: INVENTADO", "total=Total: " + brl(7_000), "mini=3 itens · " + brl(7_000)), log,
                "MVP: as duas regiões sempre juntas, cupom inválido vira erro sem mudar o total");
        List<String> totais = new ArrayList<>();
        var comBemvindo = new CarrinhoPresenter(new CarrinhoPresenter.Tela() {
            public void mostrarTotal(String t) {
                totais.add(t);
            }

            public void mostrarMini(String t) {
            }

            public void mostrarErro(String t) {
            }
        });
        comBemvindo.aoMudarQuantidade(3);
        comBemvindo.aoAplicarCupom("BEMVINDO");
        var legada = new TelaCarrinhoLegada();
        legada.aoMudarQuantidade(3);
        legada.aoAplicarCupom("BEMVINDO");
        Checks.equal(legada.textoTotal, totais.get(totais.size() - 1), "MVP = antes no total com 3 itens e BEMVINDO");
        say("a Tela foi trocada por uma lista: o fluxo inteiro foi verificado sem nenhuma interface gráfica.");
    }

    static void scenario3_viewModel() {
        title("Cenário 3 — MVVM: um estado imutável, várias telas inscritas");
        var vm = new CarrinhoViewModel();
        List<String> principal = new ArrayList<>(), mini = new ArrayList<>();
        vm.observar(e -> {
            principal.add(CarrinhoViewModel.principal(e));
            say("[principal] %s", principal.get(principal.size() - 1));
        });
        vm.observar(e -> {
            mini.add(CarrinhoViewModel.mini(e));
            say("[mini]      %s", mini.get(mini.size() - 1));
        });
        say("— o usuário muda a quantidade para 3 —");
        vm.mudarQuantidade(3);
        say("— o usuário digita um cupom inválido —");
        vm.aplicarCupom("INVENTADO");
        say("— o usuário aplica BEMVINDO —");
        vm.aplicarCupom("BEMVINDO");
        Checks.equal(List.of("1 item · " + brl(2_500), "3 itens · " + brl(7_500), "3 itens · " + brl(7_500), "3 itens · " + brl(6_750)), mini,
                "MVVM: o mini-carrinho acompanha cada mudança");
        Checks.equal(List.of(4, 4), List.of(principal.size(), mini.size()), "MVVM: as duas telas recebem os mesmos 4 estados");
        Checks.that(principal.get(2).endsWith("⚠ Cupom inválido: INVENTADO") && principal.get(2).startsWith("Total: " + brl(7_500)),
                "MVVM: cupom inválido mostra o erro e mantém o total");
        var legada = new TelaCarrinhoLegada();
        legada.aoMudarQuantidade(3);
        legada.aoAplicarCupom("BEMVINDO");
        Checks.that(principal.get(3).startsWith(legada.textoTotal + " "), "MVVM = antes no total com 3 itens e BEMVINDO");
    }

    static void scenario4_testWithoutUi() {
        title("Cenário 4 — O estado é um valor: testar vira comparar records");
        var vm = new CarrinhoViewModel();
        List<CarrinhoViewModel.Estado> historico = new ArrayList<>();
        vm.observar(historico::add);
        vm.mudarQuantidade(2);
        vm.aplicarCupom("FRETE5");
        say("estados emitidos: %d", historico.size());
        var ultimo = historico.get(historico.size() - 1);
        Checks.equal(3, historico.size(), "estado como valor: inscrição, quantidade e cupom emitem 3 estados");
        Checks.equal(new CarrinhoViewModel.Estado(2, "FRETE5", 5_000, 500, 4_500, null), ultimo, "estado como valor: o último é comparado como record");
        say("último: %s", ultimo);
        say("total esperado 2 × 25,00 − 5,00 = %s → %s", "R$ 45,00", ultimo.total() == 4_500 ? "✓" : "✗");
    }
}
