package gof.bridge;

import static gof.common.Console.say;
import static gof.common.Console.section;
import static gof.common.Console.title;

import gof.common.Checks;

import gof.bridge.after.Renderer;
import gof.bridge.after.Renderers;
import gof.bridge.after.Report;
import gof.bridge.before.Reports;
import gof.bridge.modern.Blocks;

import java.util.List;
import java.util.Locale;

/**
 * Demo do Bridge com relatórios em vários formatos, em 4 cenários.
 * Acompanhe a saída junto com docs/nivel-2/11-bridge.html.
 */
public class BridgeDemo {

    public static void main(String[] args) {
        Locale.setDefault(Locale.forLanguageTag("pt-BR"));
        scenario1_before();
        scenario2_after();
        scenario3_growth();
        scenario4_modern();
    }

    static void scenario1_before() {
        title("Cenário 1 — Antes: uma subclasse por (relatório × formato)");
        say("Classes: SalesCsv, SalesHtml, InventoryCsv, InventoryHtml");
        say("InventoryHtml.render():");
        say("  %s", new Reports.InventoryHtml().render());
        Checks.that(new Reports.InventoryHtml().render().contains("<script>"), "antes: o InventoryHtml não escapa o nome");
        Checks.that(!new Reports.SalesHtml().render().contains("<script>"), "antes: o SalesHtml escapa (a cópia é que esqueceu)");
        say("💥 <script> foi cru para a página: o escape existia em SalesHtml e não foi copiado para InventoryHtml.");
    }

    static void scenario2_after() {
        title("Cenário 2 — Depois: relatório e formato em hierarquias separadas, ligados por composição");
        for (Renderer r : List.of(new Renderers.Html(), new Renderers.Csv())) {
            say("Inventory + %s:", r.name());
            new Report.Inventory(r).render().lines().forEach(l -> say("  %s", l));
        }
        String html = new Report.Inventory(new Renderers.Html()).render();
        Checks.that(html.contains("Cabo &lt;script&gt;alert(1)&lt;/script&gt;") && !html.contains("<script>"), "depois: o escape do Html vale para o Inventory");
        Checks.equal(new Reports.InventoryHtml().render().replace("<script>alert(1)</script>", "&lt;script&gt;alert(1)&lt;/script&gt;"), html,
                "depois = antes no HTML do estoque, a menos do escape que faltava");
        Checks.equal(new Reports.InventoryCsv().render().lines().toList(), new Report.Inventory(new Renderers.Csv()).render().lines().skip(1).toList(),
                "depois = antes no CSV de estoque (o depois só acrescenta a linha de título)");
        say("O escape vive em Renderers.Html e vale para todos os relatórios. Não há o que esquecer de copiar.");

        section("Formato novo: Markdown. Um arquivo, e os dois relatórios já funcionam");
        new Report.Sales(new Renderers.Markdown()).render().lines().forEach(l -> say("  %s", l));
    }

    static void scenario3_growth() {
        title("Cenário 3 — Quantas classes conforme o sistema cresce");
        say("  %-26s %-14s %s", "relatórios × formatos", "herança (m×n)", "bridge (m+n)");
        int[][] sizes = {{2, 2}, {2, 3}, {5, 3}, {8, 4}, {12, 5}};
        for (int[] s : sizes) {
            say("  %-26s %-14d %d", s[0] + " × " + s[1], s[0] * s[1], s[0] + s[1]);
            Checks.that(s[0] * s[1] >= s[0] + s[1], "com 2 ou mais de cada lado, a herança nunca tem menos classes");
        }
        say("E o formato pode ser escolhido em runtime (o usuário clica em \"exportar como\"), o que a herança não permite.");
    }

    static void scenario4_modern() {
        title("Cenário 4 — Moderno: blocos selados como representação intermediária");
        List<Blocks.Block> doc = Blocks.inventory();
        say("O relatório devolve dados: %s", doc.stream().map(b -> b.getClass().getSimpleName()).toList());
        Checks.equal(List.of("Heading", "Table", "Paragraph"), doc.stream().map(b -> b.getClass().getSimpleName()).toList(), "o relatório são três blocos");
        for (String out : List.of(Blocks.MARKDOWN.apply(doc), Blocks.PLAIN.apply(doc))) {
            Checks.that(out.contains("FONE-01") && out.contains("CABO-02") && out.contains("2 itens"), "cada formato mostra os mesmos dados");
        }
        say("Markdown:");
        Blocks.MARKDOWN.apply(doc).lines().forEach(l -> say("  %s", l));
        say("Texto puro (formato novo = uma função):");
        Blocks.PLAIN.apply(doc).lines().forEach(l -> say("  %s", l));
        say("Testar o relatório = comparar a lista de blocos, sem parsear HTML nem CSV.");
    }
}
