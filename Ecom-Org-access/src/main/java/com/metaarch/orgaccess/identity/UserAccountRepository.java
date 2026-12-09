package com.metaarch.orgaccess.identity;

import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserAccountRepository extends JpaRepository<UserAccount, Long> {
  @EntityGraph(attributePaths = {"roles", "roles.permissions"})
  Optional<UserAccount> findByUsernameIgnoreCase(String username);
  @EntityGraph(attributePaths = {"roles", "roles.permissions"})
  Optional<UserAccount> findByEmailIgnoreCase(String email);
  @EntityGraph(attributePaths = {"roles", "roles.permissions"})
  Optional<UserAccount> findByOauthSubject(String oauthSubject);
  @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"roles", "roles.permissions"})
  Optional<UserAccount> findWithRolesById(Long id);
  boolean existsByUsernameIgnoreCase(String username);
  boolean existsByEmailIgnoreCase(String email);
}
