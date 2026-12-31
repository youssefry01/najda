package com.najda.backend.security.ratelimit;

import jakarta.servlet.http.HttpServletRequest;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Who a request really comes from, for limits per visitor. Behind a proxy the server only sees the proxy, so one limit
 * would be shared by strangers and an attacker would get a fresh one with every connection.
 */
@Component
public class ClientAddress {

    /** Render sits behind Cloudflare, which overwrites this header: a visitor cannot choose its value. */
    private static final String CLOUDFLARE_HEADER = "CF-Connecting-IP";
    private static final int IPV6_NETWORK_BYTES = 8;

    private final String header;

    public ClientAddress(ProtectionProperties properties, @Value("${RENDER:false}") boolean onRender) {
        this.header = StringUtils.hasText(properties.clientIpHeader()) ? properties.clientIpHeader()
                : onRender ? CLOUDFLARE_HEADER : null;
    }

    public String of(HttpServletRequest request) {
        String reported = header == null ? null : request.getHeader(header);
        String address = isAddress(reported) ? reported.trim() : request.getRemoteAddr();
        return address != null && address.contains(":") ? network(address) : address;
    }

    /** One home gets billions of IPv6 addresses, so the network counts, not the single address. */
    private static String network(String ipv6) {
        try {
            byte[] bytes = InetAddress.getByName(ipv6).getAddress();
            return bytes.length == 4
                    ? InetAddress.getByAddress(bytes).getHostAddress()
                    : InetAddress.getByAddress(Arrays.copyOf(Arrays.copyOf(bytes, IPV6_NETWORK_BYTES), bytes.length)).getHostAddress();
        } catch (UnknownHostException e) {
            return ipv6;
        }
    }

    /** Digits and separators only, so that looking it up can never turn into a DNS request. */
    private static boolean isAddress(String value) {
        return value != null && value.trim().matches("[0-9a-fA-F:.]{3,45}") && !value.trim().matches("[0-9a-fA-F]+");
    }
}
