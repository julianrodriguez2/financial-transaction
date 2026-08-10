package com.reconforge.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

@Component
public class ProblemDetailAccessDeniedHandler implements AccessDeniedHandler {

  private final ProblemDetailAuthenticationEntryPoint authenticationEntryPoint;

  public ProblemDetailAccessDeniedHandler(
      ProblemDetailAuthenticationEntryPoint authenticationEntryPoint) {
    this.authenticationEntryPoint = authenticationEntryPoint;
  }

  @Override
  public void handle(
      HttpServletRequest request,
      HttpServletResponse response,
      AccessDeniedException accessDeniedException)
      throws IOException {
    authenticationEntryPoint.writeProblem(
        response,
        request,
        HttpStatus.FORBIDDEN,
        "You do not have permission to perform this action.");
  }
}
