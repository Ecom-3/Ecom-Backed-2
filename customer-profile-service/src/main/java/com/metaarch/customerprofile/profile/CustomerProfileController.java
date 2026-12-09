package com.metaarch.customerprofile.profile;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api/v1/profiles")
public class CustomerProfileController {
  private final CustomerProfileService service;
  public CustomerProfileController(CustomerProfileService service) { this.service = service; }
  @GetMapping("/me") ProfileResponse me(Authentication auth) {
    try { return service.get(auth.getName()); }
    catch (org.springframework.web.server.ResponseStatusException error) {
      if (error.getStatusCode() != HttpStatus.NOT_FOUND || !(auth instanceof org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken jwt)) throw error;
      String customerId = jwt.getToken().getClaimAsString("customerId");
      java.util.UUID profileId = customerId == null
          ? java.util.UUID.nameUUIDFromBytes(("profile:" + auth.getName()).getBytes(java.nio.charset.StandardCharsets.UTF_8))
          : java.util.UUID.fromString(customerId);
      String name = jwt.getToken().getClaimAsString("name");
      String phone = jwt.getToken().getClaimAsString("phone");
      String email = jwt.getToken().getClaimAsString("email");
      return new ProfileResponse(profileId, auth.getName(), name == null ? auth.getName() : name,
          phone, email, null, null, null, null, null);
    }
  }
  @PutMapping("/me") ProfileResponse save(Authentication auth, @Valid @RequestBody ProfileRequest request) { String id = auth instanceof org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken jwt ? jwt.getToken().getClaimAsString("customerId") : null; return service.upsert(auth.getName(), request, id == null ? null : java.util.UUID.fromString(id)); }
  @DeleteMapping("/me") @ResponseStatus(HttpStatus.NO_CONTENT) void delete(Authentication auth) { service.delete(auth.getName()); }
  @GetMapping("/{username}") ProfileResponse byUsername(@PathVariable String username) { return service.get(username); }
}
