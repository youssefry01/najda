package com.najda.backend.security.ratelimit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class ClientAddressTest {

    private static final String PROXY = "10.0.0.7";

    @Test
    void onRenderTheVisitorCountsAndNotTheProxy() {
        assertEquals("197.43.1.2", onRender().of(request("CF-Connecting-IP", "197.43.1.2")));
        assertEquals(PROXY, onRender().of(request("X-Other", "197.43.1.2")));
    }

    @Test
    void aHeaderNobodyVouchesForIsIgnored() {
        ClientAddress ownServer = new ClientAddress(limits("", 10, 10), false);
        assertEquals(PROXY, ownServer.of(request("CF-Connecting-IP", "1.1.1.1")));
        assertEquals(PROXY, onRender().of(request("X-Forwarded-For", "1.1.1.1")));
    }

    @Test
    void anotherProxyCanBeNamed() {
        assertEquals("1.1.1.1", new ClientAddress(limits("X-Real-IP", 10, 10), false).of(request("X-Real-IP", "1.1.1.1")));
    }

    @Test
    void whatIsNotAnAddressIsIgnored() {
        for (String value : new String[] {"", "evil.example", "abcdef", "1.2.3.4, 5.6.7.8", "x".repeat(5000)}) {
            assertEquals(PROXY, onRender().of(request("CF-Connecting-IP", value)), value);
        }
    }

    @Test
    void oneIpv6NetworkIsOneVisitor() {
        String home = onRender().of(request("CF-Connecting-IP", "2a05:d018:152f:6200:1::1"));
        assertEquals(home, onRender().of(request("CF-Connecting-IP", "2a05:d018:152f:6200:ffff::9")));
        assertNotEquals(home, onRender().of(request("CF-Connecting-IP", "2a05:d018:152f:6201::1")));
    }

    private static ClientAddress onRender() {
        return new ClientAddress(limits("", 10, 10), true);
    }

    static ProtectionProperties limits(String header, int perAddress, int perUser) {
        return new ProtectionProperties(header, perAddress, perUser, 3, 3);
    }

    private static MockHttpServletRequest request(String header, String value) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/incidents/mine");
        request.setRemoteAddr(PROXY);
        request.addHeader(header, value);
        return request;
    }
}
