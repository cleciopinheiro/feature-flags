package io.github.cleciopinheiro.featureflags.security;

import io.github.cleciopinheiro.featureflags.environment.EnvironmentService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Authenticates SDK calls by the {@code X-API-Key} header. The principal is the
 * {@link io.github.cleciopinheiro.featureflags.environment.Environment} the key belongs to.
 * Requests without a valid key continue unauthenticated and are rejected with 401 by the
 * authorization rules.
 */
public class ApiKeyAuthenticationFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-API-Key";

    private final EnvironmentService environments;

    public ApiKeyAuthenticationFilter(EnvironmentService environments) {
        this.environments = environments;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String apiKey = request.getHeader(HEADER);
        if (apiKey != null && !apiKey.isBlank()) {
            environments.findByApiKey(apiKey.trim()).ifPresent(environment -> {
                var authentication = UsernamePasswordAuthenticationToken.authenticated(environment, null,
                        List.of(new SimpleGrantedAuthority("ROLE_SDK")));
                SecurityContextHolder.getContext().setAuthentication(authentication);
            });
        }
        chain.doFilter(request, response);
    }
}
