package com.example.librarymanagementsystem.service;
import com.example.librarymanagementsystem.model.*;
import com.example.librarymanagementsystem.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.util.UriComponentsBuilder;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.LocalDateTime;
import java.util.*;
@Service @RequiredArgsConstructor @Transactional
public class DigitalReaderRegistrationService {
 private static final SecureRandom RANDOM=new SecureRandom();
 private final LibraryUserRepository users; private final DigitalReaderEmailTokenRepository tokens;
 private final PasswordEncoder encoder; private final AuditService audit; private final ObjectProvider<JavaMailSender> mailSenders;
 @Value("${spring.mail.host:}") private String mailHost;
 @Value("${spring.mail.username:}") private String mailUsername;
 @Value("${library.notifications.from:}") private String configuredFrom;
 @Value("${library.registration.public-base-url:http://localhost:8080}") private String publicBaseUrl;
 public void register(String email,String username,String password){
  String e=email==null?"":email.trim().toLowerCase(Locale.ROOT), u=username==null?"":username.trim().toLowerCase(Locale.ROOT);
  if(!isValidEmail(e))throw new IllegalArgumentException("Enter a valid email address.");
  if(!StringUtils.hasText(u)||u.length()>80||!u.matches("[a-z0-9._-]+"))throw new IllegalArgumentException("Username must use letters, numbers, dots, underscores or hyphens (maximum 80 characters).");
  if(password==null||password.length()<12||password.length()>100)throw new IllegalArgumentException("Password must contain 12 to 100 characters.");
  if(users.findByEmailIgnoreCase(e).isPresent()||users.findByUsernameIgnoreCase(u).isPresent())throw new IllegalArgumentException("An account may already exist with those details. Try signing in or contact the library.");
  LibraryUser reader=new LibraryUser();reader.setUsername(u);reader.setEmail(e);reader.setEmailVerified(false);reader.setPassword(encoder.encode(password));reader.setRole(LibraryUser.Role.MEMBER);reader.setMember(null);reader.setEnabled(false);reader=users.save(reader);
  byte[] bytes=new byte[32];RANDOM.nextBytes(bytes);String raw=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  DigitalReaderEmailToken token=new DigitalReaderEmailToken();token.setUser(reader);token.setTokenHash(hash(raw));token.setExpiresAt(LocalDateTime.now().plusHours(24));tokens.deleteByUser_Id(reader.getId());tokens.save(token);
  sendEmail(e,raw);audit.record("DIGITAL_READER_REGISTRATION_REQUESTED","LIBRARY_USER",reader.getId(),null,"username="+u+", emailVerification=PENDING");
 }
 public void verify(String raw){
  if(!StringUtils.hasText(raw)||raw.length()>100)throw invalid();
  DigitalReaderEmailToken token=tokens.findByTokenHash(hash(raw)).orElseThrow(this::invalid);
  if(token.getExpiresAt()==null||!token.getExpiresAt().isAfter(LocalDateTime.now())){tokens.delete(token);throw invalid();}
  LibraryUser reader=token.getUser();
  if(reader.getRole()!=LibraryUser.Role.MEMBER||reader.getMember()!=null||reader.getEmail()==null)throw invalid();
  reader.setEmailVerified(true);reader.setEnabled(true);users.save(reader);tokens.delete(token);
  audit.record("DIGITAL_READER_EMAIL_VERIFIED","LIBRARY_USER",reader.getId(),null,"emailVerification=VERIFIED");
 }
 private boolean isValidEmail(String email){
  if(!StringUtils.hasText(email)||email.length()>254)return false;
  int at=email.indexOf('@');
  if(at<=0||at!=email.lastIndexOf('@')||at>=email.length()-3)return false;
  String local=email.substring(0,at),domain=email.substring(at+1);
  if(local.length()>64||local.startsWith(".")||local.endsWith(".")||local.contains("..")||domain.startsWith(".")||domain.endsWith(".")||domain.contains("..")||domain.indexOf('.')<1)return false;
  for(int i=0;i<local.length();i++){char ch=local.charAt(i);if(!(ch>='a'&&ch<='z'||ch>='0'&&ch<='9'||"._%+-".indexOf(ch)>=0))return false;}
  for(int i=0;i<domain.length();i++){char ch=domain.charAt(i);if(!(ch>='a'&&ch<='z'||ch>='0'&&ch<='9'||ch=='.'||ch=='-'))return false;if(ch=='-'&&(i==0||i==domain.length()-1||domain.charAt(i-1)=='.'||(i+1<domain.length()&&domain.charAt(i+1)=='.')))return false;}
  return true;
 }
 private void sendEmail(String to,String raw){
  if(!StringUtils.hasText(mailHost))throw new IllegalStateException("Email verification is temporarily unavailable. Please try again later.");
  JavaMailSender sender=mailSenders.getIfAvailable();if(sender==null)throw new IllegalStateException("Email verification is temporarily unavailable. Please try again later.");
  String link=UriComponentsBuilder.fromUriString(publicBaseUrl).path("/verify-email").queryParam("token",raw).build().encode().toUriString();
  SimpleMailMessage m=new SimpleMailMessage();String from=StringUtils.hasText(configuredFrom)?configuredFrom:mailUsername;if(StringUtils.hasText(from))m.setFrom(from);
  m.setTo(to);m.setSubject("Verify your LibrarySpace reader account");m.setText("Verify your email within 24 hours using this secure link:\n\n"+link+"\n\nIgnore this email if you did not request the account.");sender.send(m);
 }
 private IllegalArgumentException invalid(){return new IllegalArgumentException("This verification link is invalid or has expired. Request a new one.");}
 private String hash(String value){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));}catch(NoSuchAlgorithmException ex){throw new IllegalStateException(ex);}}
}