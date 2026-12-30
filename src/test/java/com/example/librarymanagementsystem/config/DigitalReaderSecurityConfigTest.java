package com.example.librarymanagementsystem.config;
import com.example.librarymanagementsystem.model.LibraryUser;
import com.example.librarymanagementsystem.repository.LibraryUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class DigitalReaderSecurityConfigTest {
 @Test void verifiedDigitalReaderGetsOnlyDigitalReaderAuthority(){
  LibraryUserRepository repo=mock(LibraryUserRepository.class);ObjectProvider<LibraryUserRepository> provider=mock(ObjectProvider.class);
  PasswordEncoder encoder=mock(PasswordEncoder.class);when(provider.getIfAvailable()).thenReturn(repo);
  LibraryUser account=new LibraryUser();account.setUsername("reader");account.setPassword("encoded");account.setRole(LibraryUser.Role.MEMBER);account.setEmail("reader@example.com");account.setEmailVerified(true);account.setEnabled(true);
  when(repo.findByUsernameIgnoreCase("reader")).thenReturn(Optional.of(account));
  UserDetailsService service=new SecurityConfig().userDetailsService(provider,encoder,"admin","secret");
  UserDetails details=service.loadUserByUsername("reader");
  assertTrue(details.getAuthorities().stream().anyMatch(a->a.getAuthority().equals("ROLE_DIGITAL_READER")));
  assertFalse(details.getAuthorities().stream().anyMatch(a->a.getAuthority().equals("ROLE_MEMBER")));
 }
 @Test void unverifiedDigitalReaderCannotAuthenticate(){
  LibraryUserRepository repo=mock(LibraryUserRepository.class);ObjectProvider<LibraryUserRepository> provider=mock(ObjectProvider.class);
  PasswordEncoder encoder=mock(PasswordEncoder.class);when(provider.getIfAvailable()).thenReturn(repo);
  LibraryUser account=new LibraryUser();account.setUsername("reader");account.setRole(LibraryUser.Role.MEMBER);account.setEmail("reader@example.com");account.setEmailVerified(false);account.setEnabled(false);
  when(repo.findByUsernameIgnoreCase("reader")).thenReturn(Optional.of(account));
  UserDetailsService service=new SecurityConfig().userDetailsService(provider,encoder,"admin","secret");
  assertThrows(UsernameNotFoundException.class,()->service.loadUserByUsername("reader"));
 }
}