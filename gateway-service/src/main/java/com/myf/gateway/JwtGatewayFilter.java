package com.myf.gateway;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.List;

@Component
public class JwtGatewayFilter implements GlobalFilter, Ordered {
    private static final Logger log = LoggerFactory.getLogger(JwtGatewayFilter.class);
    private final SecretKey key;
    private static final List<String> PUBLIC_PATHS = List.of(
        "/api/auth/login", "/api/auth/register/cliente", "/actuator/health", "/actuator/prometheus", "/swagger-ui", "/v3/api-docs");
    public JwtGatewayFilter(@Value("${jwt.secret}") String secret){this.key=Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));}
    @Override public Mono<Void> filter(ServerWebExchange exchange,GatewayFilterChain chain){
        String path=exchange.getRequest().getURI().getPath();HttpMethod method=exchange.getRequest().getMethod();
        boolean publicPasswordRecovery = HttpMethod.POST.equals(method)
                && (path.equals("/api/auth/recuperar-contrasena")
                || path.equals("/api/auth/validar-codigo")
                || path.equals("/api/auth/restablecer-contrasena"));
        if(publicPasswordRecovery || PUBLIC_PATHS.stream().anyMatch(path::startsWith)) return chain.filter(exchange);
        boolean publicProduct = path.equals("/api/productos") || path.matches("/api/productos/\\d+");
        if(HttpMethod.GET.equals(method)&&publicProduct) return chain.filter(exchange);
        boolean publicInventoryAvailability = HttpMethod.GET.equals(method)
                && path.equals("/api/inventario/publico/disponibilidad");
        if(publicInventoryAvailability) return chain.filter(exchange);
        boolean clientOrders=HttpMethod.GET.equals(method)&&path.equals("/api/ventas/mis-pedidos");
        boolean clientCheckout=HttpMethod.POST.equals(method)&&path.equals("/api/ventas/checkout");
        boolean clientOrderUpload=HttpMethod.POST.equals(method)&&path.matches("/api/ventas/\\d+/comprobante");
        boolean clientProfileRead=HttpMethod.GET.equals(method)&&path.equals("/api/clientes/mi-perfil");
        boolean clientProfileWrite=HttpMethod.PUT.equals(method)&&
                (path.equals("/api/clientes/mi-perfil")||path.equals("/api/clientes/mi-perfil/contrasena"));
        boolean clientProfile=clientProfileRead||clientProfileWrite;
        String header=exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if(header==null||!header.startsWith("Bearer ")){exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);return exchange.getResponse().setComplete();}
        try{
            Claims claims=Jwts.parser().verifyWith(key).build().parseSignedClaims(header.substring(7)).getPayload();
            Object roles=claims.get("roles");
            Collection<?> roleValues=roles instanceof Collection<?> values?values:List.of();
            boolean isAdmin=roleValues.contains("ADMIN");
            boolean isClient=roleValues.contains("CLIENTE");
            boolean authorized=(clientCheckout||clientOrders||clientProfile)?isClient:(clientOrderUpload?(isClient||isAdmin):isAdmin);
            if(!authorized){log.warn("Forbidden request method={} path={} roles={}", method, path, roleValues);exchange.getResponse().setStatusCode(HttpStatus.FORBIDDEN);return exchange.getResponse().setComplete();}
            String userRole=clientCheckout||clientOrders||clientProfile||clientOrderUpload&&isClient?"CLIENTE":"ADMIN";
            ServerWebExchange mutated=exchange.mutate().request(b->b.headers(h->{h.remove("X-User-Email");h.remove("X-User-Id");h.remove("X-User-Role");h.set("X-User-Email",claims.getSubject());h.set("X-User-Id",String.valueOf(claims.get("userId")));h.set("X-User-Role",userRole);})).build();
            return chain.filter(mutated);
        }catch(Exception ex){exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);return exchange.getResponse().setComplete();}
    }
    @Override public int getOrder(){return -100;}
}
