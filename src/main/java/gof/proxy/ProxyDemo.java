package gof.proxy;

import static gof.common.Console.say;
import static gof.common.Console.section;
import static gof.common.Console.title;

import gof.common.Checks;

import gof.proxy.after.LazyCatalog;
import gof.proxy.after.ProtectedCatalog;
import gof.proxy.before.Controllers;
import gof.proxy.modern.Proxies;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Demo do Proxy com um catálogo remoto em 4 cenários.
 * Acompanhe a saída junto com docs/nivel-2/08-proxy.html.
 */
public class ProxyDemo {

    public static void main(String[] args) {
        Locale.setDefault(Locale.forLanguageTag("pt-BR"));
        scenario1_before();
        scenario2_virtual();
        scenario3_protection();
        scenario4_dynamic();
    }

    static void scenario1_before() {
        title("Cenário 1 — Antes: conexão ansiosa e permissão copiada");
        RemoteCatalog.connections = 0;
        long t = System.nanoTime();
        Controllers.WebController web = new Controllers.WebController();
        say("Subir o controller e responder o health check: %s em %d ms, %d conexão aberta (sem nenhum uso do catálogo)",
                web.health(), ms(t), RemoteCatalog.connections);
        Checks.equal(1, RemoteCatalog.connections, "antes: o health check já abriu a conexão");
        String webAnswer = web.changePrice("VIEWER", "CABO-02", 1);
        say("Web, papel VIEWER, alterar preço: %s", webAnswer);
        Checks.equal("403", webAnswer, "antes: o controller web confere o papel");
        Controllers.NightlyRepricingJob job = new Controllers.NightlyRepricingJob();
        job.run("VIEWER");
        say("Job noturno, papel VIEWER, alterar preço: aceito → CABO-02 agora custa %d centavo  💥", job.catalog().find("CABO-02").cents());
        say("Conexões abertas: %d (uma por cliente que fez new RemoteCatalog())", RemoteCatalog.connections);
        Checks.equal(1L, job.catalog().find("CABO-02").cents(), "antes: o job, sem a cópia da regra, aceitou o VIEWER");
        Checks.equal(2, RemoteCatalog.connections, "antes: uma conexão por cliente");
    }

    static void scenario2_virtual() {
        title("Cenário 2 — Proxy virtual: o real só nasce quando alguém precisa");
        RemoteCatalog.connections = 0;
        long t = System.nanoTime();
        LazyCatalog catalog = new LazyCatalog(RemoteCatalog::new);
        say("Criar o proxy: %d ms, conectado? %s", ms(t), catalog.isConnected());
        Checks.that(!catalog.isConnected() && RemoteCatalog.connections == 0, "o proxy virtual nasce sem conexão");
        t = System.nanoTime();
        var p = catalog.find("FONE-01");
        say("Primeiro find(): %s em %d ms (conectou agora)", p.name(), ms(t));
        t = System.nanoTime();
        catalog.find("CABO-02");
        say("Segundo find():  %d ms (conexão já existe). Conexões abertas: %d", ms(t), RemoteCatalog.connections);
        Checks.that(catalog.isConnected() && RemoteCatalog.connections == 1, "o primeiro uso conecta, e só uma vez");
        Checks.equal("Fone Bluetooth", p.name(), "pelo proxy, o mesmo produto do catálogo real");
    }

    static void scenario3_protection() {
        title("Cenário 3 — Proxy de proteção: a regra viaja com o objeto");
        String[] role = {"VIEWER"};
        Catalog catalog = new ProtectedCatalog(new LazyCatalog(RemoteCatalog::new), () -> role[0]);
        say("Leitura como VIEWER: %s", catalog.find("CABO-02"));
        Checks.equal(4990L, catalog.find("CABO-02").cents(), "leitura passa para qualquer papel");
        List<String> allowed = new ArrayList<>();
        for (String r : List.of("VIEWER", "ADMIN")) {
            role[0] = r;
            try {
                catalog.updatePrice("CABO-02", 3_990);
                allowed.add(r);
                say("updatePrice como %-6s ✓ novo preço %d", r, catalog.find("CABO-02").cents());
            } catch (SecurityException e) {
                say("updatePrice como %-6s ✗ %s", r, e.getMessage());
            }
        }
        Checks.equal(List.of("ADMIN"), allowed, "o proxy de proteção só deixa o ADMIN alterar preço");
        Checks.equal(3990L, catalog.find("CABO-02").cents(), "a alteração do ADMIN chegou ao catálogo real");
        say("Web, job noturno, CLI: todos recebem o mesmo Catalog protegido. Não há o que esquecer de copiar.");
        say("Proxies compostos: Protected → Lazy → Remote. Cada camada controla uma coisa.");
    }

    static void scenario4_dynamic() {
        title("Cenário 4 — Moderno: proxy dinâmico do JDK, um handler para qualquer interface");
        List<String> log = new ArrayList<>();
        Catalog timed = Proxies.timed(Catalog.class, new LazyCatalog(RemoteCatalog::new), log::add);
        var fone = timed.find("FONE-01");
        timed.find("CABO-02");
        say("Classe do objeto recebido: %s", timed.getClass().getSimpleName());
        Checks.that(java.lang.reflect.Proxy.isProxyClass(timed.getClass()), "o JDK gerou a classe do proxy");
        Checks.equal("Fone Bluetooth", fone.name(), "o proxy dinâmico devolve o que o real devolve");
        Checks.equal(2, log.size(), "uma medição por chamada");
        log.forEach(l -> say("  %s", l));

        section("A armadilha da autoinvocação (a mesma do @Transactional do Spring)");
        List<String> audit = new ArrayList<>();
        Proxies.OrderService svc = Proxies.audited(Proxies.OrderService.class, new Proxies.OrderServiceImpl(), audit::add);
        svc.place("PED-1");
        svc.placeAll(List.of("PED-2", "PED-3"));
        say("place(PED-1) chamado de fora e placeAll(PED-2, PED-3) que chama this.place():");
        audit.forEach(a -> say("  %s", a));
        Checks.equal(List.of("[auditoria] place[PED-1]"), audit, "só a chamada de fora passa pelo proxy; this.place() não");
        say("PED-2 e PED-3 não foram auditados: this.place() chama o objeto real e não passa pelo proxy.");
        say("No Spring é o mesmo: um método @Transactional chamado de dentro da própria classe não abre transação.");
    }

    private static long ms(long t) {
        return (System.nanoTime() - t) / 1_000_000;
    }
}
