package edu.course.schoolsync;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

class NjuEhallClientTest {

    @Test
    void recoversFrom403ViaAppShowAndFallsBackWhenNextTermUnpublished() throws Exception {
        AtomicBoolean kcbcxActivated = new AtomicBoolean(false);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        try {
            server.createContext(
                    "/appShow",
                    ex -> {
                        kcbcxActivated.set(true);
                        ex.getResponseHeaders().add("Set-Cookie", "_WEU=fresh-token; Path=/");
                        ex.sendResponseHeaders(200, 0);
                        ex.close();
                    });
            server.createContext(
                    "/jwapp/sys/wdkb/modules/xskcb/cxxsjbxx.do",
                    ex -> writeJson(ex, "{\"code\":\"0\",\"datas\":{\"cxxsjbxx\":{\"rows\":[{\"XM\":\"测试同学\",\"YXMC\":\"软件学院\",\"ZYMC\":\"软件工程\",\"XZNJ\":\"2024\"}]}}}"));
            server.createContext(
                    "/jwapp/sys/kcbcx/modules/bjkcb/dqxnxq.do",
                    ex -> writeJson(ex, "{\"code\":\"0\",\"datas\":{\"dqxnxq\":{\"rows\":[{\"DM\":\"2026-2027-1\"}]}}}"));
            server.createContext(
                    "/jwapp/sys/cjcx/modules/cjcx/cxxscjd.do",
                    ex -> writeJson(ex, "{\"code\":\"0\",\"datas\":{\"cxxscjd\":{\"rows\":[{\"XNXQDM\":\"2025-2026-1\",\"KCH\":\"25000210\",\"KCM\":\"数据结构\",\"XF\":\"4\",\"ZCJ\":\"88\",\"SFJG\":\"\"}]}}}"));
            server.createContext(
                    "/jwapp/sys/wdkb/modules/xskcb/cxxskclb.do",
                    ex -> writeJson(ex, "{\"code\":\"0\",\"datas\":{\"cxxskclb\":{\"rows\":[{\"JXBID\":\"JXB-1\",\"KCH\":\"25000310\",\"JXBMC\":\"软工I01班\",\"XF\":\"4\",\"SKJS\":\"刘钦\",\"ZCXQJCDD\":\"周五 5-7节 1-18周 仙Ⅱ-301\",\"XKLY_DISPLAY\":\"指选\"}]}}}"));
            server.createContext(
                    "/jwapp/sys/kcbcx/modules/qxkcb/qxfbkccx.do",
                    ex -> {
                        String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                        if (!kcbcxActivated.get()) {
                            byte[] html = "<html><title>403</title></html>".getBytes(StandardCharsets.UTF_8);
                            ex.sendResponseHeaders(403, html.length);
                            ex.getResponseBody().write(html);
                            ex.close();
                            return;
                        }
                        if (body.contains("2026-2027-2")) {
                            writeJson(ex, "{\"code\":\"0\",\"datas\":{\"qxfbkccx\":{\"rows\":[]}}}");
                            return;
                        }
                        writeJson(
                                ex,
                                "{\"code\":\"0\",\"datas\":{\"qxfbkccx\":{\"totalSize\":2,\"rows\":["
                                        + "{\"JXBID\":\"JXB-1\",\"KCH\":\"25000310\",\"KCM\":\"软工I\",\"KXH\":\"01\",\"XF\":\"4\",\"SKJS\":\"刘钦\",\"KRL\":\"60\",\"XKZRS\":\"48\",\"YPSJDD\":\"周五 5-7节 1-18周 仙Ⅱ-301\"},"
                                        + "{\"JXBID\":\"JXB-2\",\"KCH\":\"25000410\",\"KCM\":\"操作系统\",\"KXH\":\"01\",\"XF\":\"4\",\"SKJS\":\"王老师\",\"KRL\":\"80\",\"XKZRS\":\"50\",\"YPSJDD\":\"周二 3-4节 1-16周 仙Ⅱ-202\"}"
                                        + "]}}}");
                    });
            server.start();

            String base = "http://127.0.0.1:" + server.getAddress().getPort();
            SchoolSyncProperties props = new SchoolSyncProperties();
            props.setPortalBase(base);
            props.setAppBase(base);
            props.setCasBase(base);

            NjuEhallClient client = new NjuEhallClient(props, new ObjectMapper());
            MemoryCookieJar jar = new MemoryCookieJar(Set.of("127.0.0.1"));
            var bundle = client.fetchBundle(jar);

            assertThat(bundle.currentTermCode()).isEqualTo("2026-2027-1");
            assertThat(bundle.catalogTermCode()).isEqualTo("2026-2027-1");
            assertThat(bundle.termPublished()).isFalse();
            assertThat(bundle.timetable()).hasSize(1);
            assertThat(bundle.transcript()).hasSize(1);
            assertThat(bundle.transcript().get(0).passed()).isTrue();
            assertThat(bundle.offerings()).hasSize(2);
            assertThat(bundle.offerings().stream().map(SchoolSyncModels.RawOfferingRow::externalSectionKey))
                    .containsExactly("JXB-1", "JXB-2");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void determinesPassedFromScoreWhenSfjgBlank() {
        assertThat(NjuEhallClient.determinePassed("", new BigDecimal("75"), "75")).isTrue();
        assertThat(NjuEhallClient.determinePassed("", new BigDecimal("59"), "59")).isFalse();
        assertThat(NjuEhallClient.determinePassed("", null, "通过")).isTrue();
        assertThat(NjuEhallClient.determinePassed("", null, "不及格")).isFalse();
        assertThat(NjuEhallClient.determinePassed("0", new BigDecimal("90"), "90")).isFalse();
    }

    private static void writeJson(com.sun.net.httpserver.HttpExchange ex, String json) throws java.io.IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json; charset=UTF-8");
        ex.sendResponseHeaders(200, bytes.length);
        ex.getResponseBody().write(bytes);
        ex.close();
    }
}
