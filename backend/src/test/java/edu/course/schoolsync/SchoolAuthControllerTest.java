package edu.course.schoolsync;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class SchoolAuthControllerTest {

    @Test
    void expiredOrInvalidStateRedirectsSafelyBackToWorkspace() {
        var props = new SchoolSyncProperties();
        var gateway = new SchoolAuthGatewayService(props);
        var controller = new SchoolAuthController(gateway, null);

        var resp = controller.startAuth("invalid-state");
        assertThat(resp.getStatusCode().value()).isEqualTo(302);
        assertThat(resp.getHeaders().getLocation().toString()).isEqualTo("/student/workspace?syncError=auth_expired");

        var req = new MockHttpServletRequest("GET", "/api/school-sync/cas/authserver/login");
        var proxyResp = controller.proxyCas(req);
        assertThat(proxyResp.getStatusCode().value()).isEqualTo(302);
        assertThat(proxyResp.getHeaders().getLocation().toString()).isEqualTo("/student/workspace?syncError=auth_expired");
    }

    @Test
    void purgeCasCredentialsRemovesCastgcWhileKeepingEhallCookies() {
        var jar = new MemoryCookieJar();
        jar.ingestSetCookieHeaders(
                java.net.URI.create("https://authserver.nju.edu.cn/authserver/login"),
                java.util.List.of("CASTGC=secret-tgt; Path=/authserver; HttpOnly"));
        jar.ingestSetCookieHeaders(
                java.net.URI.create("https://ehallapp.nju.edu.cn/jwapp/sys/wdkb/*default/index.do"),
                java.util.List.of("_WEU=app-session; Path=/"));

        assertThat(jar.cookieHeaderFor(java.net.URI.create("https://authserver.nju.edu.cn/authserver/login")))
                .contains("CASTGC=secret-tgt");

        jar.purgeCasCredentials();

        assertThat(jar.cookieHeaderFor(java.net.URI.create("https://authserver.nju.edu.cn/authserver/login")))
                .isEmpty();
        assertThat(jar.cookieHeaderFor(java.net.URI.create("https://ehallapp.nju.edu.cn/jwapp/sys/wdkb/modules/xskcb/cxxskclb.do")))
                .contains("_WEU=app-session");
    }
}
