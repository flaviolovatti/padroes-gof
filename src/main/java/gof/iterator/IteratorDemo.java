package gof.iterator;

import static gof.common.Console.brl;
import static gof.common.Console.say;
import static gof.common.Console.section;
import static gof.common.Console.title;

import gof.common.Checks;

import gof.iterator.after.Orders;
import gof.iterator.modern.OrderStreams;

import java.util.ArrayList;
import java.util.ConcurrentModificationException;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Demo do Iterator com uma API de pedidos paginada em 4 cenários.
 * Acompanhe a saída junto com docs/nivel-4/21-iterator.html.
 */
public class IteratorDemo {

    static final int N = 230;
    static final int PAGE = 50;
    static final String CUSTOMER = "cliente 3";

    public static void main(String[] args) {
        Locale.setDefault(Locale.forLanguageTag("pt-BR"));
        scenario1_before();
        scenario2_after();
        scenario3_changingCollection();
        scenario4_modern();
    }

    static void scenario1_before() {
        title("Cenário 1 — Antes: cada relatório escreve o próprio laço de paginação");
        OrdersApi api = OrdersApi.withOrders(N);
        var reports = new gof.iterator.before.OrderReports(api);
        say("%d pedidos na API, páginas de %d: 4 cheias e uma de %d.", N, PAGE, N % PAGE);

        api.resetRequests();
        List<String> csv = reports.exportCsv();
        say("exportCsv:          %3d linhas            %d requisições  (do/while: certo)", csv.size(), api.requests());
        Checks.that(csv.size() == N && api.requests() == 5, "antes: o do/while do CSV busca as 5 páginas e exporta tudo");
        beforeCsv = csv;

        api.resetRequests();
        long revenue = reports.totalRevenue();
        int revenueRequests = api.requests();
        long real = new gof.iterator.after.OrderReports(new Orders(OrdersApi.withOrders(N), PAGE)).totalRevenue();
        say("totalRevenue:       %15s      %d requisições", brl(revenue), revenueRequests);
        say("💥 O faturamento real é %s: faltam %s.", brl(real), brl(real - revenue));
        long lastPagePaid = OrderStreams.orders(OrdersApi.withOrders(N), PAGE).skip(4L * PAGE)
                .filter(o -> o.status().equals("PAGO")).mapToLong(Order::totalCents).sum();
        Checks.equal(real - revenue, lastPagePaid, "antes: o que falta no faturamento é exatamente a última página");
        realRevenue = real;
        say("   O while testa se a página está cheia antes de somá-la: a última (30 pedidos) é buscada e descartada.");

        api.resetRequests();
        Optional<Order> first = reports.firstPendingOf(CUSTOMER);
        say("firstPendingOf:     %-20s %d requisições", first.map(Order::id).orElse("-"), api.requests());
        Checks.equal(5, api.requests(), "antes: listAll() baixa tudo antes de procurar");
        firstPending = first;
        say("💥 O pedido está na segunda página, mas listAll() baixou os %d pedidos antes de procurar.", N);
        say("   Com 2 milhões de pedidos, é uma lista de 2 milhões na memória para achar um.");
    }

    private static List<String> beforeCsv;
    private static long realRevenue;
    private static Optional<Order> firstPending;

    static void scenario2_after() {
        title("Cenário 2 — Depois: um iterador sabe paginar, os relatórios só percorrem");
        OrdersApi api = OrdersApi.withOrders(N);
        Orders orders = new Orders(api, PAGE);
        var reports = new gof.iterator.after.OrderReports(orders);

        api.resetRequests();
        List<String> csv = reports.exportCsv();
        say("exportCsv:          %3d linhas            %d requisições", csv.size(), api.requests());
        Checks.equal(beforeCsv, csv, "depois = antes no CSV, linha por linha");
        api.resetRequests();
        long revenue = reports.totalRevenue();
        say("totalRevenue:       %15s      %d requisições", brl(revenue), api.requests());
        Checks.equal(realRevenue, revenue, "depois: o faturamento soma a última página");
        api.resetRequests();
        Optional<Order> first = reports.firstPendingOf(CUSTOMER);
        say("firstPendingOf:     %-20s %d requisições  (o for-each para no return, na página 2)",
                first.map(Order::id).orElse("-"), api.requests());
        Checks.equal(firstPending, first, "depois = antes: o mesmo primeiro pendente");
        Checks.equal(2, api.requests(), "depois: a busca para na página onde achou");
        say("Os três relatórios são for-each. O laço de paginação existe uma vez, em OrderIterator.hasNext().");

        section("Duas travessias ao mesmo tempo, cada uma com a sua posição");
        Iterator<Order> a = orders.iterator();
        Iterator<Order> b = orders.iterator();
        for (int i = 0; i < 3; i++) a.next();
        String fourth = a.next().id(), firstId = b.next().id();
        say("a avançou 3: próximo de a = %s", fourth);
        say("b não andou: próximo de b = %s", firstId);
        Checks.equal(beforeCsv.get(3).substring(0, beforeCsv.get(3).indexOf(';')), fourth, "cada iterador tem a sua posição: a está no quarto");
        Checks.equal(beforeCsv.get(0).substring(0, beforeCsv.get(0).indexOf(';')), firstId, "b continua no primeiro");
        say("A posição mora no iterador, não na coleção: Orders não tem \"página atual\".");
    }

    static void scenario3_changingCollection() {
        title("Cenário 3 — A coleção muda durante a travessia");
        section("Em memória: remover cancelados de uma lista");
        List<Order> firstPage = new ArrayList<>(OrdersApi.withOrders(N).pageBefore(null, PAGE).items());
        boolean failFast = false;
        try {
            for (Order o : firstPage) if (o.status().equals("CANCELADO")) firstPage.remove(o);
        } catch (ConcurrentModificationException e) {
            failFast = true;
            say("✗ for-each + list.remove(): ConcurrentModificationException");
            say("  O iterador do ArrayList é fail-fast: percebe que a lista mudou por fora e para, em vez de pular itens.");
        }
        Checks.that(failFast, "remover pela lista durante o for-each é detectado");
        firstPage = new ArrayList<>(OrdersApi.withOrders(N).pageBefore(null, PAGE).items());
        long keep = firstPage.stream().filter(o -> !o.status().equals("CANCELADO")).count();
        for (Iterator<Order> it = firstPage.iterator(); it.hasNext(); ) if (it.next().status().equals("CANCELADO")) it.remove();
        Checks.equal(keep, (long) firstPage.size(), "iterator.remove() tira só os cancelados");
        say("✓ iterator.remove(): %d pedidos restantes. Ou, sem laço: list.removeIf(o -> o.status().equals(\"CANCELADO\")).", firstPage.size());

        section("Na API: chegam 3 pedidos novos enquanto a exportação roda");
        OrdersApi offsetApi = OrdersApi.withOrders(N);
        offsetApi.afterRequest(1, () -> offsetApi.arrive(3));
        List<String> byOffset = new gof.iterator.before.OrderReports(offsetApi).exportCsv();
        say("por offset (antes):  %d linhas, %d ids distintos, %d duplicados", byOffset.size(), distinct(byOffset), byOffset.size() - distinct(byOffset));
        Checks.that(byOffset.size() - distinct(byOffset) == 3 && distinct(byOffset) == N, "por offset: os 3 pedidos novos empurram 3 já exportados de volta");
        say("💥 Os 3 pedidos novos entraram no topo e empurraram tudo: o offset 50 agora aponta para");
        say("   P-1183, que já tinha vindo na primeira página (e P-1182 e P-1181 também).");
        say("   Se um pedido sumisse no meio, o efeito seria o contrário: um pedido pulado.");

        OrdersApi cursorApi = OrdersApi.withOrders(N);
        cursorApi.afterRequest(1, () -> cursorApi.arrive(3));
        List<String> byCursor = new gof.iterator.after.OrderReports(new Orders(cursorApi, PAGE)).exportCsv();
        say("por cursor (depois): %d linhas, %d ids distintos, %d duplicados", byCursor.size(), distinct(byCursor), byCursor.size() - distinct(byCursor));
        Checks.that(byCursor.size() == N && distinct(byCursor) == N, "por cursor: cada pedido uma vez, sem duplicado");
        Checks.equal(beforeCsv, byCursor, "por cursor: exatamente o CSV sem a chegada dos novos");
        say("A posição do iterador é \"depois de P-1181\", não \"depois do 50º\": pedidos novos não a deslocam.");
        say("Como o iterador esconde a paginação, trocar offset por cursor mudou um arquivo, e nenhum relatório.");
    }

    static void scenario4_modern() {
        title("Cenário 4 — Moderno: a paginação como Stream preguiçoso");
        OrdersApi api = OrdersApi.withOrders(N);

        api.resetRequests();
        long revenue = OrderStreams.orders(api, PAGE).filter(o -> o.status().equals("PAGO")).mapToLong(Order::totalCents).sum();
        say("faturamento:            %15s   %d requisições", brl(revenue), api.requests());
        Checks.equal(realRevenue, revenue, "moderno = iterador clássico no faturamento");

        api.resetRequests();
        Optional<Order> first = OrderStreams.orders(api, PAGE).filter(o -> o.status().equals("PENDENTE") && o.customer().equals(CUSTOMER)).findFirst();
        say("pendente do cliente 3:  %-18s %d requisições", first.map(Order::id).orElse("-"), api.requests());
        Checks.that(first.equals(firstPending) && api.requests() == 2, "moderno: findFirst para na página 2");

        api.resetRequests();
        List<String> latest = OrderStreams.orders(api, PAGE).limit(10).map(Order::id).toList();
        say("10 mais recentes:       %s … %s   %d requisição", latest.get(0), latest.get(9), api.requests());
        Checks.that(latest.size() == 10 && api.requests() == 1, "moderno: limit(10) busca uma página só");

        api.resetRequests();
        List<Integer> batches = OrderStreams.pages(api, PAGE).map(p -> p.items().size()).toList();
        say("em lotes de página:     %s   %d requisições", batches, api.requests());
        Checks.equal(List.of(50, 50, 50, 50, 30), batches, "moderno: 4 páginas cheias e uma de 30");
        say("Stream.iterate(primeira, temMais, próxima) + flatMap: o iterador é do JDK, a paginação continua");
        say("escondida, e findFirst/limit param de buscar páginas assim que têm o que precisam.");
        say("Cuidado: o Stream é de uso único. Para percorrer duas vezes, chame orders(api, 50) de novo.");
    }

    private static int distinct(List<String> rows) {
        Set<String> ids = new HashSet<>();
        for (String r : rows) ids.add(r.substring(0, r.indexOf(';')));
        return ids.size();
    }
}
