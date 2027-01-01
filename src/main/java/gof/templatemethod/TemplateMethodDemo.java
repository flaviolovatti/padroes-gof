package gof.templatemethod;

import static gof.common.Console.brl;
import static gof.common.Console.say;
import static gof.common.Console.section;
import static gof.common.Console.title;

import gof.common.Checks;

import gof.templatemethod.after.FeedImporter;
import gof.templatemethod.after.FixedWidthImporter;
import gof.templatemethod.after.ReviewedJsonImporter;
import gof.templatemethod.before.CsvImporter;
import gof.templatemethod.before.JsonLinesImporter;
import gof.templatemethod.modern.FeedFormat;
import gof.templatemethod.modern.Imports;

import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

/**
 * Demo do Template Method com importação de catálogo de fornecedores em 4 cenários.
 * Acompanhe a saída junto com docs/nivel-3/16-template-method.html.
 */
public class TemplateMethodDemo {

    public static void main(String[] args) {
        Locale.setDefault(Locale.forLanguageTag("pt-BR"));
        scenario1_before();
        scenario2_after();
        scenario3_hooks();
        scenario4_modern();
    }

    static void scenario1_before() {
        title("Cenário 1 — Antes: o mesmo algoritmo copiado em cada importador");
        say("O CsvImporter recebeu as correções de março (preço ≤ 0), abril (espaços) e maio (duplicados).");
        say("O JsonLinesImporter foi copiado dele em fevereiro, antes de todas elas.");

        section("Fornecedor A, CSV: o importador corrigido");
        Catalog a = new Catalog();
        print(new CsvImporter().importFeed(Feeds.SUPPLIER_A_CSV, a), a);

        section("Fornecedor B, JSON Lines: a cópia antiga");
        Catalog b = new Catalog();
        print(new JsonLinesImporter().importFeed(Feeds.SUPPLIER_B_JSONL, b), b);
        say("💥 B-201 foi para a loja por %s, B-200 aparece %d vezes e b-202 entrou com espaços e em minúsculas.",
                brl(0), b.count("B-200"));
        Checks.equal(2L, b.count("B-200"), "antes: a cópia antiga não deduplica");
        Checks.that(b.rows().stream().anyMatch(p -> p.priceCents() == 0), "antes: a cópia antiga aceita preço zero");
        say("   As regras eram as mesmas; o código que as aplica é que eram dois.");
    }

    static void scenario2_after() {
        title("Cenário 2 — Depois: o algoritmo na base (final), o formato na subclasse");
        Catalog a = new Catalog();
        ImportReport ra = new gof.templatemethod.after.CsvImporter().importFeed(Feeds.SUPPLIER_A_CSV, a);
        print(ra, a);
        Catalog beforeA = new Catalog();
        ImportReport rBeforeA = new CsvImporter().importFeed(Feeds.SUPPLIER_A_CSV, beforeA);
        same(rBeforeA, beforeA, ra, a, "depois = antes no CSV, que já tinha as correções");
        Catalog b = new Catalog();
        print(new gof.templatemethod.after.JsonLinesImporter().importFeed(Feeds.SUPPLIER_B_JSONL, b), b);
        Checks.that(b.rows().stream().allMatch(p -> p.priceCents() > 0 && p.sku().equals(p.sku().strip().toUpperCase()) && p.name().equals(p.name().strip())),
                "depois: o JSON passa pelas mesmas regras do CSV");
        Checks.equal(1L, b.count("B-200"), "depois: o JSON deduplica");
        say("Mesmo arquivo do cenário 1: agora o JSON recusa o preço zero e o duplicado, e normaliza a webcam.");

        section("Requisito novo: Fornecedor C manda arquivo posicional");
        say("FixedWidthImporter.java: parse() com três substring() e skip() para HEADER e TRAILER.");
        Catalog c = new Catalog();
        FeedImporter fixed = new FixedWidthImporter();
        print(fixed.importFeed(Feeds.SUPPLIER_C_FIXED, c), c);
        say("Arquivos alterados: 0. Validação escrita no arquivo novo: 0 linhas. Esquecê-la não é possível.");
    }

    static void scenario3_hooks() {
        title("Cenário 3 — Ganchos: o que a subclasse pode mudar, e o que não pode");
        say("Compras pediu revisão manual de tudo acima de %s no Fornecedor B, com aviso por e-mail.",
                brl(ReviewedJsonImporter.REVIEW_ABOVE_CENTS));
        say("ReviewedJsonImporter sobrescreve dois ganchos: extraCheck() e afterImport().");
        ReviewedJsonImporter reviewed = new ReviewedJsonImporter();
        Catalog b = new Catalog();
        ImportReport rr = reviewed.importFeed(Feeds.SUPPLIER_B_JSONL, b);
        print(rr, b);
        reviewed.outbox().forEach(m -> say("✉ %s", m));
        Checks.that(b.rows().stream().allMatch(p -> p.priceCents() <= ReviewedJsonImporter.REVIEW_ABOVE_CENTS), "o gancho extraCheck() retém o que passa do limite");
        Checks.equal(1, reviewed.outbox().size(), "o gancho afterImport() avisa uma vez por importação");
        reviewedResult = rr;
        reviewedRows = b.rows();

        section("O que a subclasse não consegue fazer");
        say("importFeed() é final: sobrescrever para pular a validação não compila.");
        say("normalize() e validate() são private: nem aparecem para a subclasse.");
        say("A base chama os ganchos na ordem dela (princípio de Hollywood): skip → parse → normalize");
        say("→ validate → extraCheck → deduplica → grava → afterImport.");

        section("O custo da herança");
        say("Se o Fornecedor A (CSV) pedir a mesma revisão: ReviewedCsvImporter, repetindo os dois ganchos.");
        say("Formatos × regras extras = uma subclasse por combinação. O cenário 4 troca herança por composição.");
    }

    private static ImportReport reviewedResult;
    private static List<Product> reviewedRows;

    static void scenario4_modern() {
        title("Cenário 4 — Moderno: o template recebe funções (como o JdbcTemplate)");
        Predicate<Product> expensive = p -> p.priceCents() > 500_000;
        String reason = "acima de R$ 5.000,00, vai para revisão manual";
        FeedFormat jsonReviewed = FeedFormat.JSON_LINES.rejecting(expensive, reason);
        FeedFormat csvReviewed = FeedFormat.CSV.rejecting(expensive, reason);

        Catalog b = new Catalog();
        ImportReport rb = Imports.run(Feeds.SUPPLIER_B_JSONL, b, jsonReviewed);
        print(rb, b);
        Checks.equal(reviewedResult.rejected(), rb.rejected(), "moderno = ReviewedJsonImporter: as mesmas recusas");
        Checks.equal(reviewedRows, b.rows(), "moderno = ReviewedJsonImporter: o mesmo catálogo");
        Catalog a = new Catalog();
        print(Imports.run(Feeds.SUPPLIER_A_CSV, a, csvReviewed), a);
        Checks.that(a.rows().stream().allMatch(p -> !expensive.test(p)), "a mesma regra vale no CSV");
        Catalog plain = new Catalog(), classic = new Catalog();
        same(new gof.templatemethod.after.CsvImporter().importFeed(Feeds.SUPPLIER_A_CSV, classic), classic,
                Imports.run(Feeds.SUPPLIER_A_CSV, plain, FeedFormat.CSV), plain, "rejecting() não muda o FeedFormat.CSV original");
        say("A mesma regra em dois formatos, sem classe nova: o monitor de R$ 7.499,00 do CSV também ficou retido.");
        say("rejecting() devolve um formato com uma regra a mais; o FeedFormat.CSV original não muda.");

        section("Fornecedor D manda TSV: um formato declarado no lugar, em três linhas");
        FeedFormat tsv = FeedFormat.of("TSV", line -> line.startsWith("sku\t"), line -> {
            String[] f = line.split("\t", -1);
            return new Product(f[0], f[1], Prices.decimalToCents(f[2]));
        });
        Feed d = new Feed("Fornecedor D (TSV)", "sku\tnome\tpreco\nD-400\tPower bank 10.000 mAh\t119,90\nD-401\tCapa de silicone\t0\n");
        Catalog cd = new Catalog();
        print(Imports.run(d, cd, tsv), cd);
        say("Bom para variações pequenas e combináveis. Quando o formato tem estado e muita lógica");
        say("(conexão SFTP, paginação de API), uma classe com nome continua mais fácil de testar e de achar.");
    }

    private static void same(ImportReport r1, Catalog c1, ImportReport r2, Catalog c2, String message) {
        Checks.equal(r1.rejected(), r2.rejected(), message + ": as mesmas recusas");
        Checks.equal(c1.rows(), c2.rows(), message + ": o mesmo catálogo");
    }

    private static void print(ImportReport r, Catalog catalog) {
        Checks.equal(r.read(), r.imported() + r.rejected().size(), r.supplier() + ": toda linha lida é importada ou recusada");
        Checks.equal(r.imported(), catalog.rows().size(), r.supplier() + ": o catálogo tem o que foi importado");
        say("%s: %d lidas, %d importadas, %d recusadas", r.supplier(), r.read(), r.imported(), r.rejected().size());
        for (Product p : catalog.rows()) say("  ✓ %-6s %-24s %12s", p.sku(), "\"" + p.name() + "\"", brl(p.priceCents()));
        for (String why : r.rejected()) say("  ✗ %s", why);
    }
}
