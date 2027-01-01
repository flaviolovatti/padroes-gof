package gof.decorator;

import static gof.common.Console.say;
import static gof.common.Console.section;
import static gof.common.Console.title;

import gof.common.Checks;

import gof.decorator.after.CachingRateClient;
import gof.decorator.after.LoggingRateClient;
import gof.decorator.after.RetryingRateClient;
import gof.decorator.after.TimingRateClient;
import gof.decorator.before.CachingRetryingRateClient;
import gof.decorator.modern.Middleware;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Demo do Decorator com um cliente de câmbio em 5 cenários.
 * Acompanhe a saída junto com docs/nivel-2/07-decorator.html.
 */
public class DecoratorDemo {

    public static void main(String[] args) throws Exception {
        Locale.setDefault(Locale.forLanguageTag("pt-BR"));
        scenario1_before();
        scenario2_after();
        scenario3_orderMatters();
        scenario4_whatTimingMeasures();
        scenario5_modern();
    }

    static void scenario1_before() throws Exception {
        title("Cenário 1 — Antes: um comportamento extra, uma subclasse");
        RemoteRateApi api = new RemoteRateApi(5).failNext(true, false);
        CachingRetryingRateClient client = new CachingRetryingRateClient(api);
        say("USD = %.2f   USD = %.2f   (chamadas de rede: %d)", client.rate("USD"), client.rate("USD"), api.calls());
        Checks.equal(2, api.calls(), "antes: uma falha, um retry, e o segundo pedido vem do cache");
        RemoteRateApi api2 = new RemoteRateApi(5).failNext(true, false);
        RateClient composed = new CachingRateClient(new RetryingRateClient(api2, 3), 60_000, () -> 0);
        Checks.equal(client.rate("USD"), composed.rate("USD"), "depois = antes: cache(retry(api)) dá a mesma cotação");
        composed.rate("USD");
        Checks.equal(api.calls(), api2.calls(), "depois = antes: o mesmo número de chamadas de rede");
        say("Funciona, mas só nesta combinação. Quantas classes para N comportamentos opcionais?");
        for (int n = 1; n <= 5; n++) {
            Checks.that(orderedSubsets(n) >= 1L << n, "com ordem livre há pelo menos tantas combinações quanto com ordem fixa");
            say("  %d comportamento(s): %2d subclasses (2^%d) se a ordem for fixa; %,4d se a ordem puder variar", n, 1 << n, n, orderedSubsets(n));
        }
        say("E a ordem fica congelada: aqui o cache está sempre por fora do retry.");
    }

    static void scenario2_after() throws Exception {
        title("Cenário 2 — Depois: camadas que se encaixam em qualquer combinação");
        List<String> out = new ArrayList<>();
        long[] now = {0};
        RemoteRateApi api = new RemoteRateApi(5).failNext(true, true, false);
        CachingRateClient cache;
        RateClient client = new LoggingRateClient(
                cache = new CachingRateClient(
                        new RetryingRateClient(api, 3),
                        60_000, () -> now[0]),
                "app", out::add);

        say("Pilha: log → cache(60 s) → retry(3) → API. A API falha 2 vezes antes de responder.");
        say("USD = %.2f", client.rate("USD"));
        now[0] = 10_000;
        say("USD = %.2f (10 s depois)", client.rate("USD"));
        now[0] = 70_000;
        say("USD = %.2f (70 s depois: TTL expirou)", client.rate("USD"));
        out.forEach(l -> say("  %s", l));
        say("Chamadas de rede: %d   Cache: %s", api.calls(), cache.stats());
        Checks.equal(4, api.calls(), "2 falhas + 1 sucesso, e mais 1 quando o TTL expira");
        Checks.equal("1 hit(s), 2 miss(es)", cache.stats(), "o cache serve só o pedido dentro do TTL");
        Checks.equal(6, out.size(), "o log, por fora do cache, vê os 3 pedidos (ida e volta)");

        section("Mesma peça, outra combinação: só retry, sem cache nem log");
        RemoteRateApi api2 = new RemoteRateApi(5).failNext(true);
        RateClient bare = new RetryingRateClient(api2, 3);
        say("EUR = %.2f (chamadas de rede: %d). Nenhuma classe nova.", bare.rate("EUR"), api2.calls());
        Checks.equal(2, api2.calls(), "só retry: uma falha e um sucesso");
    }

    static void scenario3_orderMatters() throws Exception {
        title("Cenário 3 — A ordem das camadas muda o comportamento");
        List<String> a = new ArrayList<>();
        RateClient logOutside = new LoggingRateClient(new RetryingRateClient(new RemoteRateApi(1).failNext(true, true), 3), "log", a::add);
        double outside = logOutside.rate("GBP");
        say("log(retry(api)): o log vê 1 chamada, as falhas ficam escondidas");
        a.forEach(l -> say("  %s", l));

        List<String> b = new ArrayList<>();
        RateClient logInside = new RetryingRateClient(new LoggingRateClient(new RemoteRateApi(1).failNext(true, true), "log", b::add), 3);
        double inside = logInside.rate("GBP");
        Checks.equal(outside, inside, "as duas ordens devolvem a mesma cotação");
        Checks.equal(2, a.size(), "log(retry(api)): o log vê só a chamada de fora");
        Checks.equal(6, b.size(), "retry(log(api)): o log vê as 3 tentativas");
        say("retry(log(api)): o log vê cada tentativa");
        b.forEach(l -> say("  %s", l));
        say("Nenhuma é a certa: a primeira é o log da aplicação, a segunda é o log do cliente HTTP.");
    }

    static void scenario4_whatTimingMeasures() throws Exception {
        title("Cenário 4 — O que a métrica mede depende de onde ela está");
        RemoteRateApi api1 = new RemoteRateApi(40);
        TimingRateClient outer = new TimingRateClient(new CachingRateClient(api1, 60_000, () -> 0));
        for (int i = 0; i < 5; i++) outer.rate("USD");

        RemoteRateApi api2 = new RemoteRateApi(40);
        TimingRateClient inner = new TimingRateClient(api2);
        RateClient cachedInner = new CachingRateClient(inner, 60_000, () -> 0);
        for (int i = 0; i < 5; i++) cachedInner.rate("USD");

        Checks.equal(5, outer.samplesMs().size(), "timing por fora do cache mede os 5 pedidos");
        Checks.equal(1, inner.samplesMs().size(), "timing por dentro do cache mede só a ida à rede");
        Checks.equal(1, api1.calls(), "com cache, uma chamada de rede");
        Checks.equal(1, api2.calls(), "com cache, uma chamada de rede");
        say("timing(cache(api)): amostras %s ms → média %.0f ms   (latência que o usuário sente)", outer.samplesMs(), outer.averageMs());
        say("cache(timing(api)): amostras %s ms → média %.0f ms   (latência da dependência)", inner.samplesMs(), inner.averageMs());
        say("Os dois números são úteis. Misturar os dois num dashboard é o erro.");
    }

    static void scenario5_modern() throws Exception {
        title("Cenário 5 — Moderno: decoradores como funções (middleware)");
        List<String> out = new ArrayList<>();
        RemoteRateApi api = new RemoteRateApi(1).failNext(true);
        RateClient client = Middleware.stack(api,
                Middleware.logging("app", out::add),
                Middleware.spread(0.04),          // banco cobra 4% sobre a cotação comercial
                Middleware.memoize(),
                Middleware.retry(3));
        double usd = client.rate("USD");
        say("USD com spread = %.4f", usd);
        say("USD com spread = %.4f", client.rate("USD"));
        Checks.that(Math.abs(usd - new RemoteRateApi(0).rate("USD") * 1.04) < 1e-9, "spread de 4% sobre a cotação comercial");
        Checks.equal(2, api.calls(), "memoize: uma falha, um retry, e os outros pedidos vêm da memória");
        Checks.equal(2, out.size(), "o log, por fora do memoize, vê cada pedido");
        out.forEach(l -> say("  %s", l));
        say("Chamadas de rede: %d. A pilha é uma lista: fácil de montar por configuração.", api.calls());

        section("Onde você já usa Decorator sem perceber");
        say("new BufferedReader(new InputStreamReader(new GZIPInputStream(new FileInputStream(f))))");
        say("Collections.unmodifiableList(list), Collections.synchronizedMap(map)");
        say("@Transactional, @Cacheable e @Retryable do Spring: decoradores gerados em proxy");
    }

    /** Número de sequências ordenadas de subconjuntos de n elementos: Σ n!/(n-k)!. */
    private static long orderedSubsets(int n) {
        long total = 0;
        for (int k = 0; k <= n; k++) {
            long p = 1;
            for (int i = 0; i < k; i++) p *= (n - i);
            total += p;
        }
        return total;
    }
}
