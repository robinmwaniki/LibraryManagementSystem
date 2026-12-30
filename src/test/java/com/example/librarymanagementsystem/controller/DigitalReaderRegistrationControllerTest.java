package com.example.librarymanagementsystem.controller;
import com.example.librarymanagementsystem.config.SecurityConfig;
import com.example.librarymanagementsystem.service.DigitalReaderRegistrationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@WebMvcTest(DigitalReaderRegistrationController.class) @Import(SecurityConfig.class)
@TestPropertySource(properties={"library.security.admin.username=test-admin","library.security.admin.password=test-password"})
class DigitalReaderRegistrationControllerTest {
 @Autowired MockMvc mvc; @MockBean DigitalReaderRegistrationService registration;
 @Test void anonymousCanOpenReaderRegistration()throws Exception{mvc.perform(get("/register/reader")).andExpect(status().isOk()).andExpect(view().name("reader-register"));}
 @Test void registrationSubmitsEmailUsernameAndPassword()throws Exception{
  mvc.perform(post("/register/reader").param("email","reader@example.com").param("username","reader1").param("password","LongPassword#2026").param("confirmPassword","LongPassword#2026").with(csrf()))
   .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/register/reader?submitted"));
  verify(registration).register("reader@example.com","reader1","LongPassword#2026");
 }
 @Test void mismatchedPasswordsAreRejected()throws Exception{
  mvc.perform(post("/register/reader").param("email","reader@example.com").param("username","reader1").param("password","LongPassword#2026").param("confirmPassword","DifferentPassword#2026").with(csrf()))
   .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/register/reader"));verifyNoInteractions(registration);
 }
 @Test void openingVerificationLinkDoesNotActivateAccountUntilUserConfirms()throws Exception{
  mvc.perform(get("/verify-email").param("token","opaque-token")).andExpect(status().isOk()).andExpect(view().name("verify-email"));
  verifyNoInteractions(registration);
 }
 @Test void deliberatePostConfirmsEmailVerification()throws Exception{
  mvc.perform(post("/verify-email").param("token","opaque-token").with(csrf())).andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/login?verified"));
  verify(registration).verify("opaque-token");
 }
}