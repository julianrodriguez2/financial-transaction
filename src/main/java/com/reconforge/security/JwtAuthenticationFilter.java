package com.reconforge.security;

import com.reconforge.user.domain.Role;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

  private final JwtService jwtService;

  public JwtAuthenticationFilter(JwtService jwtService) {
    this.jwtService = jwtService;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    bearerToken(request)
        .flatMap(jwtService::validate)
        .ifPresent(
            currentUser -> {
              List<SimpleGrantedAuthority> authorities =
                  currentUser.roles().stream()
                      .map(Role::name)
                      .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                      .toList();
              SecurityContextHolder.getContext()
                  .setAuthentication(
                      new UsernamePasswordAuthenticationToken(currentUser, null, authorities));
            });
    filterChain.doFilter(request, response);
  }

  private java.util.Optional<String> bearerToken(HttpServletRequest request) {
    String authorization = request.getHeader("Authorization");
    if (authorization == null || !authorization.startsWith("Bearer ")) {
      return java.util.Optional.empty();
    }
    String token = authorization.substring("Bearer ".length()).trim();
    return token.isEmpty() ? java.util.Optional.empty() : java.util.Optional.of(token);
  }
}
