package gof.abstractfactory;

import static gof.common.Console.say;
import static gof.common.Console.section;
import static gof.common.Console.title;

import gof.common.Checks;

import gof.abstractfactory.after.CloudFactory;
import gof.abstractfactory.after.Clouds;
import gof.abstractfactory.after.UploadService;
import gof.abstractfactory.before.Infra;
import gof.abstractfactory.modern.Cloud;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Demo do Abstract Factory com infraestrutura de nuvem em 4 cenários.
 * Acompanhe a saída junto com docs/nivel-1/02-abstract-factory.html.
 */
public class AbstractFactoryDemo {

    public static void main(String[] args) {
        Locale.setDefault(Locale.forLanguageTag("pt-BR"));
        scenario1_before();
        scenario2_after();
        scenario3_newProduct();
        scenario4_modern();
    }

    static void scenario1_before() {
        title("Cenário 1 — Antes: uma chave de configuração por peça");
        Map<String, String> config = Map.of("storage", "aws", "queue", "gcp", "secrets", "aws");
        say("Config depois da migração parcial: %s", config);
        Infra infra = new Infra(config);
        var storage = infra.storage();
        var queue = infra.queue();
        say("Subiu sem erro: storage=%s, fila=%s, cofre=%s", storage.provider(), queue.provider(), infra.secrets().provider());
        String url = storage.put("foto.jpg", "...");
        boolean mixed = false;
        try {
            queue.publish("thumbnail:" + url);
        } catch (IllegalStateException e) {
            mixed = true;
            say("Primeiro upload: arquivo em %s, aviso para a fila → 💥 %s", url, e.getMessage());
            say("A fila do GCP recebeu uma credencial do cofre da AWS. Ninguém impediu a mistura.");
        }
        Checks.that(mixed, "antes: peças de nuvens diferentes sobem juntas e só falham no uso");

        section("O teste que esqueceu uma chave");
        Products.cloudCalls = 0;
        Infra test = new Infra(Map.of("storage", "local", "queue", "local"));   // faltou "secrets"
        test.queue();
        say("storage=local, queue=local, secrets não informado → chamadas à nuvem durante o teste: %d", Products.cloudCalls);
        Checks.equal(1, Products.cloudCalls, "antes: a chave esquecida cai no padrão da nuvem");
    }

    static void scenario2_after() {
        title("Cenário 2 — Depois: uma fábrica por família, uma decisão no sistema inteiro");
        for (String cloud : List.of("aws", "gcp", "local")) {
            Products.cloudCalls = 0;
            CloudFactory f = Clouds.fromConfig(cloud);
            UploadService svc = new UploadService(f);
            String url = svc.upload("foto.jpg", "...");
            List<String> sent = svc.queue().drain();
            say("%-16s upload → %-32s fila: %s   chamadas à nuvem: %d", f.name(), url, sent, Products.cloudCalls);
            Checks.equal(List.of("thumbnail:" + url), sent, "a fila da família recebe o aviso do upload");
            Checks.equal(cloud.equals("local") ? 0 : 3, Products.cloudCalls, "nuvem: storage, cofre e fila; local: nenhuma chamada");
            String p = f.createStorage().provider();
            Checks.that(p.equals(f.createSecrets().provider()) && p.equals(f.createQueue().provider()), "todas as peças da fábrica " + cloud + " são da mesma família");
            Products.cloudCalls = 0;
            String beforeUrl = new Infra(Map.of("storage", cloud, "queue", cloud, "secrets", cloud)).storage().put("foto.jpg", "...");
            Checks.equal(beforeUrl, url, "depois = antes com a config coerente: o mesmo destino do upload");
        }
        say("O UploadService é o mesmo nas três linhas. Peças de famílias diferentes não têm como se encontrar.");
    }

    static void scenario3_newProduct() {
        title("Cenário 3 — O custo: um produto novo mexe em todas as fábricas");
        say("Requisito: um cache (ElastiCache / Memorystore / HashMap). O que muda?");
        say("  Abstract Factory:  CloudFactory.java (+1 método) e Aws, Gcp, Local (+1 método cada) = 4 arquivos");
        say("  Família nova (Azure): 1 arquivo novo (Azure implements CloudFactory), nenhum cliente muda");
        say("Família nova é barato; produto novo é caro. Escolha o pattern se as famílias variam mais que os produtos.");
    }

    static void scenario4_modern() {
        title("Cenário 4 — Moderno: configuração selada e a família como record");
        for (String spec : List.of("aws:us-east-1", "gcp:loja-prod", "local", "aws:brasil")) {
            try {
                Cloud cloud = Cloud.parse(spec);
                Cloud.Infra infra = Cloud.build(cloud);
                String p = infra.storage().provider();
                Checks.that(p.equals(infra.queue().provider()) && p.equals(infra.secrets().provider()), "moderno: a família inteira vem de uma nuvem só");
                say("%-15s → %-22s storage=%s fila=%s cofre=%s", spec, infra.name(),
                        infra.storage().provider(), infra.queue().provider(), infra.secrets().provider());
            } catch (IllegalArgumentException e) {
                Checks.equal("aws:brasil", spec, "só a região inválida é recusada");
                say("%-15s → ✗ %s   (validado ao criar o record, antes de qualquer peça)", spec, e.getMessage());
            }
        }
        say("Infra é imutável: não existe setQueue(). E uma nuvem nova no sealed não compila até entrar no switch.");
    }
}
