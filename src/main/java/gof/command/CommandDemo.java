package gof.command;

import static gof.common.Console.say;
import static gof.common.Console.section;
import static gof.common.Console.title;

import gof.common.Checks;

import gof.command.after.DeleteText;
import gof.command.after.History;
import gof.command.after.InsertText;
import gof.command.after.MacroCommand;
import gof.command.before.Editor;
import gof.command.modern.Edit;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Demo do Command com um editor de texto em 5 cenários.
 * Acompanhe a saída junto com docs/nivel-3/15-command.html.
 */
public class CommandDemo {

    private static long snapshotChars;
    private static String beforeText;

    public static void main(String[] args) {
        Locale.setDefault(Locale.forLanguageTag("pt-BR"));
        scenario1_before();
        scenario2_undoRedo();
        scenario3_merge();
        scenario4_macro();
        scenario5_modern();
    }

    static void scenario1_before() {
        title("Cenário 1 — Antes: undo guardando cópias do documento inteiro");
        Editor ed = new Editor();
        ed.type("x".repeat(10_000));                     // documento de 10 KB
        for (int i = 0; i < 1_000; i++) ed.type("a");    // 1.000 teclas
        snapshotChars = ed.undoMemoryChars();
        beforeText = ed.doc().text();
        Checks.equal(1_000 * 10_000L + 999 * 1_000 / 2, snapshotChars, "antes: uma cópia inteira por tecla (10.000 + i caracteres na i-ésima)");
        say("Documento: %,d caracteres.  Guardado só para undo: %,d caracteres (~%,d MB, 1 byte por caractere)",
                ed.doc().length(), snapshotChars, snapshotChars / 1024 / 1024);
        ed.undo();
        Checks.equal(beforeText.substring(0, beforeText.length() - 1), ed.doc().text(), "antes: undo volta uma letra");
        say("Undo funciona, mas: sem redo, sem macro, e cada Ctrl+Z desfaz uma letra.");
    }

    static void scenario2_undoRedo() {
        title("Cenário 2 — Depois: cada operação é um objeto com execute() e undo()");
        Document doc = new Document();
        History h = new History(100);
        h.execute(new InsertText(doc, 0, "Olá mundo"));
        h.execute(new InsertText(doc, 4, "lindo "));
        h.execute(new DeleteText(doc, 0, 4));
        say("depois de 3 comandos:   %-20s undo=%s", doc, h.undoLabels());
        Checks.equal("lindo mundo", doc.text(), "3 comandos aplicados em ordem");
        h.undo();
        say("undo:                   %-20s redo=%s", doc, h.redoLabels());
        Checks.equal("Olá lindo mundo", doc.text(), "undo desfaz só o último");
        h.undo();
        say("undo:                   %s", doc);
        Checks.equal("Olá mundo", doc.text(), "undo de novo desfaz o penúltimo");
        h.redo();
        say("redo:                   %s", doc);
        Checks.equal("Olá lindo mundo", doc.text(), "redo reaplica o que o undo desfez");

        section("Ação nova depois de um undo descarta o redo");
        h.undo();
        h.execute(new InsertText(doc, doc.length(), "!"));
        say("undo + digitar \"!\":    %-20s redo=%s", doc, h.redoLabels());
        Checks.that(h.redoLabels().isEmpty() && !h.redo(), "ação nova depois de undo descarta o redo");
        Checks.equal("Olá mundo!", doc.text(), "a ação nova vale sobre o estado desfeito");
        while (h.undo()) { }
        Checks.equal("", doc.text(), "desfazer tudo volta ao documento vazio");

        section("Memória: o mesmo teste do cenário 1");
        Document big = new Document();
        History hb = new History(10_000);
        hb.execute(new InsertText(big, 0, "x".repeat(10_000)));
        for (int i = 0; i < 1_000; i++) hb.execute(new InsertText(big, big.length(), "a"));
        say("Guardado para undo: %,d caracteres (só os deltas), contra %,d dos snapshots.", big.length(), snapshotChars);
        Checks.equal(beforeText, big.text(), "depois = antes: as mesmas teclas dão o mesmo documento");
    }

    static void scenario3_merge() {
        title("Cenário 3 — Ctrl+Z desfaz a palavra, não a letra (mergeWith)");
        Document doc = new Document();
        History h = new History(100);
        for (char c : "Olá mundo".toCharArray()) h.execute(new InsertText(doc, doc.length(), String.valueOf(c)));
        say("9 teclas → pilha de undo: %s", h.undoLabels());
        Checks.equal(2, h.undoLabels().size(), "9 teclas viram 2 entradas: o agrupamento para no espaço");
        h.undo();
        say("undo: %s", doc);
        Checks.equal("Olá ", doc.text(), "o primeiro undo tira a palavra inteira");
        h.undo();
        say("undo: %s", doc);
        Checks.equal("", doc.text(), "o segundo undo tira a outra");
        say("A regra de agrupamento (para no espaço) mora no próprio comando.");
    }

    static void scenario4_macro() {
        title("Cenário 4 — Substituir tudo: vários comandos, um undo (MacroCommand)");
        Document doc = new Document();
        History h = new History(100);
        h.execute(new InsertText(doc, 0, "gato preto, gato branco, gato"));
        h.seal();
        say("antes:   %s", doc);
        String original = doc.text();
        h.execute(replaceAll(doc, "gato", "cão"));
        say("depois:  %s   undo=%s", doc, h.undoLabels().getFirst());
        Checks.equal(original.replace("gato", "cão"), doc.text(), "a macro substitui todas as ocorrências");
        h.undo();
        say("1 undo:  %s", doc);
        Checks.equal(original, doc.text(), "um undo desfaz a macro inteira");
    }

    static void scenario5_modern() {
        title("Cenário 5 — Moderno: comando como dado (records selados + log)");
        var ed = new gof.command.modern.Editor();
        ed.perform(new Edit.Insert(0, "Olá mundo"));
        ed.perform(new Edit.Insert(9, "!"));
        ed.perform(new Edit.Delete(0, "Olá "));
        ed.undo();
        say("texto: \"%s\"", ed.text());
        List<String> wire = ed.log().stream().map(Edit::encode).toList();
        say("log serializado (o que iria para disco ou para a rede): %s", wire);

        var replica = new gof.command.modern.Editor();
        wire.stream().map(Edit::decode).forEach(replica::perform);
        say("outra máquina reaplica o log: \"%s\"  iguais? %s", replica.text(), replica.text().equals(ed.text()));
        Checks.equal("Olá mundo!", ed.text(), "moderno: o undo tira o último Delete");
        Checks.equal(ed.text(), replica.text(), "reaplicar o log dá o mesmo texto");
        Checks.equal(wire, replica.log().stream().map(Edit::encode).toList(), "o log decodificado codifica igual");

        section("O inverso é uma função pura, e o Delete leva o que apagou");
        boolean conflict = false;
        try {
            gof.command.modern.Editor.apply("Olá mundo", new Edit.Delete(0, "Oi"));
        } catch (IllegalStateException e) {
            conflict = true;
            say("aplicar Delete(0, \"Oi\") em \"Olá mundo\": %s", e.getMessage());
            say("Carregar o texto apagado permite detectar conflito em vez de apagar a coisa errada.");
        }
        Checks.that(conflict, "Delete com texto diferente do que está lá é conflito");
        Checks.equal("mundo", gof.command.modern.Editor.apply("Olá mundo", new Edit.Delete(0, "Olá ")), "Delete com o texto certo apaga");
    }

    /** Monta um macro com um Delete + Insert para cada ocorrência, da direita para a esquerda. */
    static MacroCommand replaceAll(Document doc, String find, String replacement) {
        List<Integer> positions = new ArrayList<>();
        Matcher m = Pattern.compile(Pattern.quote(find)).matcher(doc.text());
        while (m.find()) positions.add(m.start());
        List<gof.command.after.Command> steps = new ArrayList<>();
        for (int i = positions.size() - 1; i >= 0; i--) {      // de trás para frente: posições não se deslocam
            int pos = positions.get(i);
            steps.add(new DeleteText(doc, pos, find.length()));
            steps.add(new InsertText(doc, pos, replacement));
        }
        return new MacroCommand("Substituir \"" + find + "\" por \"" + replacement + "\"", steps);
    }
}
