package com.metaarch.orgaccess.customer;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import jakarta.servlet.http.HttpServletRequest;
import com.fasterxml.jackson.annotation.JsonAlias;
import com.metaarch.orgaccess.identity.IdentityService;
import com.metaarch.orgaccess.auth.AuthService;
import com.metaarch.orgaccess.auth.AuthResponse;
import com.metaarch.orgaccess.auth.LoginRequest;
import org.springframework.security.core.AuthenticationException;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth/customer")
public class CustomerAuthController {
  private final CustomerAuthService service;
  private final AuthService authService;
  private final IdentityService identities;
  public CustomerAuthController(CustomerAuthService service, AuthService authService, IdentityService identities) {
    this.service=service;
    this.authService=authService;
    this.identities=identities;
  }
  public record Signup(@NotBlank @Size(max=120) String name,
      @NotBlank @Email @Size(max=190) String email,
      @NotBlank @Size(max=30) String mobile,
      @NotBlank @Size(min=8,max=72) String password,
      @NotBlank @Size(max=72) String confirmPassword) { @Override public String toString() { return "[credentials redacted]"; } }
  public record Login(@JsonAlias("username") @NotBlank @Size(max=190) String email,
      @NotBlank @Size(max=100) String password) { @Override public String toString() { return "[credentials redacted]"; } }
  public record Send(@NotBlank @Size(max=190) String destination, @Pattern(regexp="SIGNUP|RESET|MOBILE|EMAIL_LOGIN") @NotNull String purpose) {}
  public record Verify(@NotBlank @Size(max=36) String challengeId, @Pattern(regexp="\\d{6}") @NotNull String code) { @Override public String toString() { return "[verification redacted]"; } }
  public record Reset(@NotBlank @Size(max=36) String challengeId, @NotBlank @Size(max=100) String resetToken,
      @NotBlank @Size(min=8,max=72) String password, @NotBlank @Size(max=72) String confirmPassword) {}
  @GetMapping("/options") public Object options() { return Map.of("mobileOtpEnabled",service.mobileEnabled()); }
  @PostMapping("/register") public Object register(@Valid @RequestBody Signup input, HttpServletRequest request) {
    service.rate("ip:"+request.getRemoteAddr(),30); return service.register(input);
  }
  @PostMapping("/login") public Object login(@Valid @RequestBody Login input, HttpServletRequest request) {
    service.rate("ip:"+request.getRemoteAddr(),60);
    String identifier=input.email().trim().toLowerCase(java.util.Locale.ROOT);
    service.rate("legacy-login:"+identifier,10);
    try {
      AuthResponse staff=authService.authenticate(new LoginRequest(input.email(), input.password()));
      var account=identities.requireUser(staff.username());
      String role=staff.roles().stream()
          .filter(value -> value.startsWith("ROLE_"))
          .map(value -> value.substring("ROLE_".length()).toLowerCase(java.util.Locale.ROOT).replace('_','-'))
          .findFirst().orElse("user");
      Map<String,Object> user=new java.util.LinkedHashMap<>();
      user.put("id",account.getId());
      user.put("userId",account.getId());
      user.put("username",account.getUsername());
      user.put("email",account.getEmail());
      user.put("phone",account.getMobile());
      user.put("name",account.getDisplayName());
      user.put("role",role);
      user.put("roles",staff.roles());
      Map<String,Object> response=new java.util.LinkedHashMap<>();
      response.put("token",staff.token());
      response.put("user",user);
      response.put("username",staff.username());
      response.put("roles",staff.roles());
      response.put("expiresInMillis",staff.expiresInMillis());
      return response;
    } catch (AuthenticationException staffAuthenticationFailed) {
      return service.login(input);
    }
  }
  @PostMapping("/otp/send") public Object send(@Valid @RequestBody Send input, HttpServletRequest request) {
    service.rate("ip:"+request.getRemoteAddr(),30); return service.send(input);
  }
  @PostMapping("/otp/verify") public Object verify(@Valid @RequestBody Verify input, HttpServletRequest request) {
    service.rate("verify-ip:"+request.getRemoteAddr(),60); return service.verify(input);
  }
  @PostMapping("/password/reset") public Object reset(@Valid @RequestBody Reset input, HttpServletRequest request) {
    service.rate("reset-ip:"+request.getRemoteAddr(),30); service.reset(input); return Map.of("message","Password reset. Please log in.");
  }
}
