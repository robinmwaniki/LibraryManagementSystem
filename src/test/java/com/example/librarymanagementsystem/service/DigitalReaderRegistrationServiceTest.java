package com.example.librarymanagementsystem.service;
import com.example.librarymanagementsystem.model.*;
import com.example.librarymanagementsystem.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import java.time.LocalDateTime;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
@ExtendWith(MockitoExtension.class)
class DigitalReaderRegistrationServiceTest {
 @Mock LibraryUserRepository users; @Mock DigitalReaderEmailTokenRepository tokens; @Mock PasswordEncoder encoder;
 @Mock AuditService audit; @Mock ObjectProvider<JavaMailSender> providers; @Mock JavaMailSender sender;
 @InjectMocks DigitalReaderRegistrationService service;
 @BeforeEach void setup(){ReflectionTestUtils.setField(service,"mailHost","smtp.example.test");ReflectionTestUtils.setField(service,"mailUsername","noreply@example.test");ReflectionTestUtils.setField(service,"publicBaseUrl","https://library.example.test");lenient().when(providers.getIfAvailable()).thenReturn(sender);}
 @Test void createsDisabledUnverifiedReaderAndSendsOpaqueToken(){
  when(users.findByEmailIgnoreCase("reader@example.com")).thenReturn(Optional.empty());when(users.findByUsernameIgnoreCase("reader1")).thenReturn(Optional.empty());
  when(encoder.encode("LongPassword#2026")).thenReturn("encoded");when(users.save(any(LibraryUser.class))).thenAnswer(i->{LibraryUser u=i.getArgument(0);u.setId(9L);return u;});
  when(tokens.save(any(DigitalReaderEmailToken.class))).thenAnswer(i->i.getArgument(0));
  service.register(" Reader@Example.com ","Reader1","LongPassword#2026");
  ArgumentCaptor<LibraryUser> uc=ArgumentCaptor.forClass(LibraryUser.class);verify(users).save(uc.capture());
  assertEquals(LibraryUser.Role.MEMBER,uc.getValue().getRole());assertNull(uc.getValue().getMember());assertFalse(uc.getValue().isEnabled());assertFalse(uc.getValue().isEmailVerified());assertEquals("reader@example.com",uc.getValue().getEmail());
  ArgumentCaptor<DigitalReaderEmailToken> tc=ArgumentCaptor.forClass(DigitalReaderEmailToken.class);verify(tokens).save(tc.capture());
  assertEquals(64,tc.getValue().getTokenHash().length());assertFalse(tc.getValue().getTokenHash().contains("token"));
  ArgumentCaptor<SimpleMailMessage> mc=ArgumentCaptor.forClass(SimpleMailMessage.class);verify(sender).send(mc.capture());assertTrue(mc.getValue().getText().contains("https://library.example.test/verify-email?token="));
 }
 @Test void malformedEmailIsRejectedWithoutSaving(){assertThrows(IllegalArgumentException.class,()->service.register("reader@@example.com","reader1","LongPassword#2026"));verify(users,never()).save(any());}
 @Test void emailWithHyphenatedDomainIsAcceptedByValidation(){when(users.findByEmailIgnoreCase("reader@sub-domain.example.com")).thenReturn(Optional.empty());when(users.findByUsernameIgnoreCase("reader1")).thenReturn(Optional.empty());when(encoder.encode("LongPassword#2026")).thenReturn("encoded");when(users.save(any(LibraryUser.class))).thenAnswer(i->{LibraryUser u=i.getArgument(0);u.setId(12L);return u;});when(tokens.save(any(DigitalReaderEmailToken.class))).thenAnswer(i->i.getArgument(0));service.register("reader@sub-domain.example.com","reader1","LongPassword#2026");verify(sender).send(any(SimpleMailMessage.class));}
 @Test void duplicateEmailIsRejectedBeforeSaving(){when(users.findByEmailIgnoreCase("reader@example.com")).thenReturn(Optional.of(new LibraryUser()));assertThrows(IllegalArgumentException.class,()->service.register("reader@example.com","reader1","LongPassword#2026"));verify(users,never()).save(any());}
 @Test void expiredVerificationTokenIsRejected(){DigitalReaderEmailToken t=new DigitalReaderEmailToken();t.setExpiresAt(LocalDateTime.now().minusMinutes(1));when(tokens.findByTokenHash(anyString())).thenReturn(Optional.of(t));assertThrows(IllegalArgumentException.class,()->service.verify("expired"));verify(tokens).delete(t);}
 @Test void validTokenActivatesDigitalReaderOnly(){LibraryUser u=new LibraryUser();u.setRole(LibraryUser.Role.MEMBER);u.setEmail("reader@example.com");u.setEmailVerified(false);u.setEnabled(false);DigitalReaderEmailToken t=new DigitalReaderEmailToken();t.setUser(u);t.setExpiresAt(LocalDateTime.now().plusHours(1));when(tokens.findByTokenHash(anyString())).thenReturn(Optional.of(t));service.verify("valid");assertTrue(u.isEmailVerified());assertTrue(u.isEnabled());verify(users).save(u);verify(tokens).delete(t);}
 @Test void missingSmtpFailsClosed(){ReflectionTestUtils.setField(service,"mailHost","");when(users.findByEmailIgnoreCase("reader@example.com")).thenReturn(Optional.empty());when(users.findByUsernameIgnoreCase("reader1")).thenReturn(Optional.empty());when(encoder.encode("LongPassword#2026")).thenReturn("encoded");when(users.save(any(LibraryUser.class))).thenAnswer(i->{LibraryUser u=i.getArgument(0);u.setId(11L);return u;});assertThrows(IllegalStateException.class,()->service.register("reader@example.com","reader1","LongPassword#2026"));}
}