package gof.prototype;

import static gof.common.Console.say;
import static gof.common.Console.section;
import static gof.common.Console.title;

import gof.common.Checks;

import gof.prototype.after.Document;
import gof.prototype.after.PrototypeRegistry;
import gof.prototype.before.ShallowDocument;
import gof.prototype.before.TemplateLoader;
import gof.prototype.modern.Doc;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Demo do Prototype com modelos de proposta comercial em 4 cenários.
 * Acompanhe a saída junto com docs/nivel-1/04-prototype.html.
 */
public class PrototypeDemo {

    public static void main(String[] args) {
        Locale.setDefault(Locale.forLanguageTag("pt-BR"));
        scenario1_reload();
        scenario2_shallowClone();
        scenario3_deepCopy();
        scenario4_modern();
    }

    static void scenario1_reload() {
        title("Cenário 1 — Antes: cada proposta lê o modelo do disco");
        TemplateLoader.loads = 0;
        long t = System.nanoTime();
        for (int i = 0; i < 20; i++) TemplateLoader.load().title = "Proposta para cliente " + i;
        say("20 propostas: %d leituras do modelo, %,d ms", TemplateLoader.loads, (System.nanoTime() - t) / 1_000_000);
        Checks.equal(20, TemplateLoader.loads, "antes: uma leitura do disco por proposta");
    }

    static void scenario2_shallowClone() {
        title("Cenário 2 — A otimização ingênua: Cloneable e super.clone()");
        ShallowDocument template = TemplateLoader.load();
        ShallowDocument acme = template.clone();
        ShallowDocument globex = template.clone();
        acme.title = "Proposta Acme";
        acme.sections.get(1).set(1, "200 entregas por mês em SP.");
        acme.styles.put("cor", "#C13838");
        say("Acme mudou o título, o escopo e a cor.");
        say("  título do modelo:  %s   (String: cópia independente)", template.title);
        say("  escopo do modelo:  %s   💥", template.sections.get(1).get(1));
        say("  escopo da Globex:  %s   💥", globex.sections.get(1).get(1));
        say("  cor da Globex:     %s   💥", globex.styles.get("cor"));
        say("  acme.sections == template.sections? %s. A cópia rasa copiou a referência, não a lista.", acme.sections == template.sections);
        Checks.equal("Proposta comercial", template.title, "a String trocada no clone não afeta o modelo");
        Checks.that(acme.sections == template.sections && acme.styles == template.styles, "a cópia rasa compartilha listas e mapa");
        Checks.equal("200 entregas por mês em SP.", globex.sections.get(1).get(1), "a edição da Acme vazou para a Globex");
        Checks.equal("#C13838", globex.styles.get("cor"), "a cor da Acme vazou para a Globex");
    }

    static void scenario3_deepCopy() {
        title("Cenário 3 — Depois: copy() profunda e um registro de protótipos");
        TemplateLoader.loads = 0;
        Document base = fromLoaded(TemplateLoader.load());
        PrototypeRegistry registry = new PrototypeRegistry();
        registry.register("proposta-pj", base);
        Document pf = base.copy().title("Proposta pessoa física");
        pf.section("Preço").paragraphs().set(0, "Parcelado em até 10x.");
        registry.register("proposta-pf", pf);
        say("Modelos registrados: %s (o disco foi lido %d vez)", registry.keys(), TemplateLoader.loads);
        String baseSummary = base.summary();

        long t = System.nanoTime();
        List<Document> made = new ArrayList<>();
        for (int i = 0; i < 20; i++) made.add(registry.create("proposta-pj").title("Proposta cliente " + i));
        say("20 propostas por cópia: %,d ms", (System.nanoTime() - t) / 1_000_000);
        Checks.equal(1, TemplateLoader.loads, "depois: o disco é lido uma vez, as propostas vêm por cópia");
        Checks.equal(20L, made.stream().map(Document::summary).distinct().count(), "cada cópia tem o seu título");

        Document acme = registry.create("proposta-pj").title("Proposta Acme");
        acme.section("Escopo").paragraphs().set(0, "200 entregas por mês em SP.");
        acme.styles().put("cor", "#C13838");
        Document globex = registry.create("proposta-pj");
        say("Acme editada:   %s", acme.summary());
        say("Globex intacta: %s", globex.summary());
        say("Cor da Globex: %s. Cada cópia tem as suas listas e o seu mapa.", globex.styles().get("cor"));
        say("Variação PF:    %s", registry.create("proposta-pf").summary());
        Checks.equal(baseSummary, globex.summary(), "a cópia profunda sai igual ao protótipo");
        Checks.equal(baseSummary, base.summary(), "editar cópias não muda o protótipo");
        Checks.equal("#0E7C78", globex.styles().get("cor"), "cada cópia tem o seu mapa de estilos");
        Checks.equal(baseSummary.replace("Itens a definir.", "200 entregas por mês em SP.").replace("Proposta comercial", "Proposta Acme"), acme.summary(),
                "a Acme muda só o título e o escopo");
        Checks.equal(baseSummary.replace("A combinar.", "Parcelado em até 10x.").replace("Proposta comercial", "Proposta pessoa física"),
                registry.create("proposta-pf").summary(), "a variação PF muda só o título e o preço");
    }

    static void scenario4_modern() {
        title("Cenário 4 — Moderno: dados imutáveis e compartilhamento estrutural");
        Doc template = new Doc("Proposta comercial", List.of(
                new Doc.Section("Apresentação", List.of("Somos especialistas em logística.")),
                new Doc.Section("Escopo", List.of("Itens a definir.")),
                new Doc.Section("Preço", List.of("A combinar."))),
                Map.of("fonte", "IBM Plex Sans", "cor", "#0E7C78"));
        Doc acme = template.withTitle("Proposta Acme").withSection("Escopo", List.of("200 entregas por mês em SP."));
        say("modelo: %s", template.sections().get(1).paragraphs());
        say("acme:   %s", acme.sections().get(1).paragraphs());
        say("Seção Apresentação é o mesmo objeto nos dois? %s  (reaproveitada, sem cópia)",
                acme.sections().get(0) == template.sections().get(0));
        say("Seção Escopo é o mesmo objeto?                %s (só o que mudou foi criado)",
                acme.sections().get(1) == template.sections().get(1));
        Checks.equal(List.of("Itens a definir."), template.sections().get(1).paragraphs(), "moderno: o modelo não muda");
        Checks.that(acme.sections().get(0) == template.sections().get(0) && acme.sections().get(2) == template.sections().get(2),
                "moderno: as seções que não mudaram são compartilhadas");
        boolean immutable = false;
        try {
            template.sections().get(0).paragraphs().add("x");
        } catch (UnsupportedOperationException e) {
            immutable = true;
            say("Tentar alterar o modelo: UnsupportedOperationException. Nada para copiar, nada para vazar.");
        }
        Checks.that(immutable, "moderno: o modelo é imutável");
    }

    private static Document fromLoaded(ShallowDocument d) {
        List<Document.Section> sections = new ArrayList<>();
        for (List<String> s : d.sections) sections.add(new Document.Section(s.getFirst(), s.subList(1, s.size())));
        return new Document(d.title, sections, d.styles);
    }
}
