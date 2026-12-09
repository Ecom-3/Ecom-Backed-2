package com.metaarch.orgaccess.auth;

import com.fasterxml.jackson.annotation.JsonAlias;

public record LoginRequest(
  @JsonAlias("email")
  String username,
  String password
) {
}
