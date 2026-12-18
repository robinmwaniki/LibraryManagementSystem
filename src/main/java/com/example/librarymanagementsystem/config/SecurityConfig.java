package com.example.librarymanagementsystem.config;

import com.example.librarymanagementsystem.repository.LibraryUserRepository;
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
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {
    @Bean
    PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }

    @Bean
    UserDetailsService userDetailsService(LibraryUserRepository users) {
        return username -> users.findByUsernameIgnoreCase(username)
                .filter(com.example.librarymanagementsystem.model.LibraryUser::isEnabled)
                .map(account -> User.withUsername(account.getUsername())
                        .password(account.getPassword()).roles(account.getRole().name()).build())
                .orElseThrow(() -> new UsernameNotFoundException("Account is unavailable."));
    }

    @Bean
    AuthenticationSuccessHandler authenticationSuccessHandler() {
        return (request, response, authentication) -> {
            boolean member = authentication.getAuthorities().stream()
                    .anyMatch(authority -> authority.getAuthority().equals("ROLE_MEMBER"));
            response.sendRedirect(request.getContextPath() + (member ? "/member/dashboard" : "/"));
        };
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, AuthenticationSuccessHandler successHandler) throws Exception {
        http.authorizeHttpRequests(auth -> auth
                    .requestMatchers("/login", "/css/**", "/js/**", "/images/**",
                            "/webjars/**", "/actuator/health").permitAll()
                    .requestMatchers("/audit/**", "/api/audit/**", "/settings/**", "/users/**",
                            "/api/fines/**").hasRole("ADMIN")
                    .requestMatchers(HttpMethod.POST, "/api/books/**")
                            .hasAnyRole("ADMIN", "LIBRARIAN")
                    .requestMatchers(HttpMethod.PUT, "/api/books/**")
                            .hasAnyRole("ADMIN", "LIBRARIAN")
                    .requestMatchers(HttpMethod.DELETE, "/api/books/**")
                            .hasAnyRole("ADMIN", "LIBRARIAN")
                    .requestMatchers("/books/add", "/books/edit/**", "/books/update/**", "/books/delete/**")
                            .hasAnyRole("ADMIN", "LIBRARIAN")
                    .anyRequest().authenticated())
                .formLogin(form -> form.loginPage("/login").successHandler(successHandler).permitAll())
                .logout(logout -> logout.logoutSuccessUrl("/login?logout")
                        .invalidateHttpSession(true).clearAuthentication(true))
                .httpBasic(Customizer.withDefaults());
        return http.build();
    }
}