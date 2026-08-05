package com.reconforge.security.authentication;

public class InvalidCredentialsException extends RuntimeException {

  public InvalidCredentialsException() {
    super("Invalid credentials.");
  }
}
