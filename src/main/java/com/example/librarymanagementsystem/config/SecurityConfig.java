package com.example.librarymanagementsystem.config;

import com.example.librarymanagementsystem.model.LibraryUser;
import com.example.librarymanagementsystem.model.Member;
import com.example.librarymanagementsystem.repository.LibraryUserRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.util.Assert;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {
    @Bean
    PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }

    @Bean
    UserDetailsService userDetailsService(ObjectProvider<LibraryUserRepository> userRepositories,
            PasswordEncoder encoder,
            @Value("${library.security.admin.username:admin}") String bootstrapUsername,
            @Value("${library.security.admin.password:}") String bootstrapPassword) {
        LibraryUserRepository users = userRepositories.getIfAvailable();
        if (users == null) {
            Assert.hasText(bootstrapUsername, "Set LIBRARY_ADMIN_USERNAME for the test security slice.");
            Assert.hasText(bootstrapPassword, "Set LIBRARY_ADMIN_PASSWORD for the test security slice.");
            return new InMemoryUserDetailsManager(User.withUsername(bootstrapUsername)
                    .password(encoder.encode(bootstrapPassword)).roles("ADMIN").build());
        }
        return username -> users.findByUsernameIgnoreCase(username)
                .filter(LibraryUser::isEnabled)
                .filter(account -> account.getRole() != LibraryUser.Role.MEMBER
                        || (account.getMember() != null && account.getMember().getStatus() == Member.MembershipStatus.ACTIVE)
                        || (account.getMember() == null && account.getEmail() != null && account.isEmailVerified()))
                .map(account -> {
                    User.UserBuilder builder = User.withUsername(account.getUsername()).password(account.getPassword());
                    return account.getRole() == LibraryUser.Role.MEMBER && account.getMember() == null
                            ? builder.roles("DIGITAL_READER").build()
                            : builder.roles(account.getRole().name()).build();
                })
                .orElseThrow(() -> new UsernameNotFoundException("Account is unavailable."));
    }

    @Bean
    AuthenticationSuccessHandler authenticationSuccessHandler() {
        return (request, response, authentication) -> {
            boolean digitalReader = authentication.getAuthorities().stream()
                    .anyMatch(authority -> authority.getAuthority().equals("ROLE_DIGITAL_READER"));
            boolean member = authentication.getAuthorities().stream()
                    .anyMatch(authority -> authority.getAuthority().equals("ROLE_MEMBER"));
            response.sendRedirect(request.getContextPath() + (digitalReader ? "/reader/dashboard" : (member ? "/member/dashboard" : "/dashboard")));
        };
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, AuthenticationSuccessHandler successHandler,
            ObjectProvider<com.example.librarymanagementsystem.service.GoogleOidcUserService> googleServices) throws Exception {
        http.authorizeHttpRequests(auth -> auth
                    .requestMatchers("/", "/login", "/register", "/register/reader", "/verify-email", "/explore", "/oauth2/**", "/login/oauth2/**", "/css/**", "/js/**", "/images/**", "/webjars/**", "/actuator/health").permitAll()
                    .requestMatchers("/member/digital-loans/**").hasAnyRole("MEMBER", "DIGITAL_READER")
                    .requestMatchers("/member/**").hasRole("MEMBER")
                    .requestMatchers("/reader/**").hasRole("DIGITAL_READER")
                    .requestMatchers("/audit/**", "/api/audit/**", "/settings/**", "/users/**", "/api/fines/**").hasRole("ADMIN")
                    .requestMatchers("/api/acquisitions/**", "/members/**", "/borrowings/**", "/reservations/**", "/reports/**",
                            "/inventory/**", "/notifications/**", "/api/members/**", "/api/borrowings/**",
                            "/api/reservations/**").hasAnyRole("ADMIN", "LIBRARIAN")
                    .requestMatchers(HttpMethod.POST, "/api/books/**").hasAnyRole("ADMIN", "LIBRARIAN")
                    .requestMatchers(HttpMethod.PUT, "/api/books/**").hasAnyRole("ADMIN", "LIBRARIAN")
                    .requestMatchers(HttpMethod.DELETE, "/api/books/**").hasAnyRole("ADMIN", "LIBRARIAN")
                    .requestMatchers("/books/add", "/books/edit/**", "/books/update/**", "/books/delete/**", "/books/import", "/books/import/**", "/books/*/inventory", "/books/*/inventory/**")
                            .hasAnyRole("ADMIN", "LIBRARIAN")
                    .requestMatchers("/dashboard").hasAnyRole("ADMIN", "LIBRARIAN")
                    .anyRequest().authenticated())
                .formLogin(form -> form.loginPage("/login").successHandler(successHandler).permitAll())
                .logout(logout -> logout.logoutSuccessUrl("/login?logout")
                        .invalidateHttpSession(true).clearAuthentication(true))
                .httpBasic(Customizer.withDefaults());
        com.example.librarymanagementsystem.service.GoogleOidcUserService google = googleServices.getIfAvailable();
        if (google != null) {
            http.oauth2Login(oauth -> oauth.loginPage("/login")
                    .userInfoEndpoint(userInfo -> userInfo.oidcUserService(google))
                    .successHandler(successHandler));
        }
        return http.build();
    }
}