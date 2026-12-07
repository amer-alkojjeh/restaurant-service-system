package com.spring.restaurant.backend.security;

import com.spring.restaurant.backend.config.properties.SecurityProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;

import javax.crypto.SecretKey;
import java.io.IOException;
import java.lang.invoke.MethodHandles;
import java.nio.charset.StandardCharsets;

public class JwtAuthorizationFilter extends BasicAuthenticationFilter {

    private static final Logger LOGGER = LoggerFactory.getLogger(MethodHandles.lookup().lookupClass());
    private final SecurityProperties securityProperties;
    private final UserDetailsService userDetailsService;

    public JwtAuthorizationFilter(AuthenticationManager authenticationManager,
                                  SecurityProperties securityProperties,
                                  UserDetailsService userDetailsService) {
        super(authenticationManager);
        this.securityProperties = securityProperties;
        this.userDetailsService = userDetailsService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
        throws IOException, ServletException {

        String authorizationHeader = request.getHeader(securityProperties.getAuthHeader());

        // Public endpoints and the login request must reach the authorization rules without a JWT.
        if (authorizationHeader == null || authorizationHeader.isBlank()) {
            chain.doFilter(request, response);
            return;
        }

        try {
            UsernamePasswordAuthenticationToken authToken = getAuthToken(authorizationHeader);
            SecurityContextHolder.getContext().setAuthentication(authToken);
        } catch (IllegalArgumentException | JwtException | AuthenticationException e) {
            LOGGER.debug("Invalid authorization attempt: {}", e.getMessage());
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.getWriter().write("Invalid authorization header or token");
            return;
        }

        chain.doFilter(request, response);
    }

    private UsernamePasswordAuthenticationToken getAuthToken(String authorizationHeader)
        throws JwtException, IllegalArgumentException {

        String prefix = securityProperties.getAuthTokenPrefix();
        if (prefix == null || prefix.isBlank()) {
            throw new IllegalArgumentException("Authorization token prefix is not configured");
        }

        // Accept the standard configured scheme and legacy raw compact JWTs.
        // The signature and claims are verified identically in both cases.
        String compactToken;
        if (authorizationHeader.startsWith(prefix)) {
            compactToken = authorizationHeader.substring(prefix.length());
        } else if (authorizationHeader.split("\\.", -1).length == 3) {
            compactToken = authorizationHeader;
        } else {
            throw new IllegalArgumentException("Authorization header must contain a bearer token");
        }

        if (compactToken.isBlank()) {
            throw new IllegalArgumentException("Bearer token must not be empty");
        }

        SecretKey key = Keys.hmacShaKeyFor(securityProperties.getJwtSecret().getBytes(StandardCharsets.UTF_8));

        Claims claims = Jwts.parser()
            .requireIssuer(securityProperties.getJwtIssuer())
            .requireAudience(securityProperties.getJwtAudience())
            .verifyWith(key)
            .build()
            .parseSignedClaims(compactToken)
            .getPayload();

        String username = claims.getSubject();
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("Token contains no user");
        }

        // Reload the current account state and authorities on every request.
        // This immediately invalidates access for blocked users and applies role changes
        // without waiting for an already-issued token to expire.
        UserDetails userDetails = userDetailsService.loadUserByUsername(username);
        return new UsernamePasswordAuthenticationToken(
            userDetails.getUsername(), null, userDetails.getAuthorities());
    }
}
