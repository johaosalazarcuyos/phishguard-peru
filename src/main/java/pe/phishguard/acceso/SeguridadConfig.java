package pe.phishguard.acceso;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.header.writers.CrossOriginOpenerPolicyHeaderWriter;
import org.springframework.security.web.header.writers.CrossOriginResourcePolicyHeaderWriter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.security.web.session.HttpSessionEventPublisher;
import pe.phishguard.auditoria.AuditoriaService;
import pe.phishguard.auditoria.CategoriaAuditoria;

import java.time.Instant;

/**
 * E05 · HU-15 a HU-18. El webhook de WhatsApp sigue protegido por su firma HMAC (no usa sesión ni CSRF);
 * el panel exige contraseña + código TOTP, y sus permisos dependen del rol.
 */
@Configuration
@EnableWebSecurity
@EnableConfigurationProperties(PanelProperties.class)
public class SeguridadConfig {

    /** Solo scripts propios y la librería del código QR; nada de estilos o scripts en línea. */
    private static final String CSP = "default-src 'self'; script-src 'self' https://cdnjs.cloudflare.com; "
            + "style-src 'self'; img-src 'self' data:; object-src 'none'; base-uri 'none'; "
            + "form-action 'self'; frame-ancestors 'none'";

    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    /** Necesario para que el límite de una sesión por usuario sepa cuándo expira una sesión. */
    @Bean
    HttpSessionEventPublisher httpSessionEventPublisher() {
        return new HttpSessionEventPublisher();
    }

    @Bean
    SecurityFilterChain seguridad(HttpSecurity http, AccesoService acceso, AuditoriaService auditoria,
                                  AdministradorRepository administradores,
                                  SecurityContextRepository contextRepository) throws Exception {
        http
                .securityContext(c -> c.securityContextRepository(contextRepository))
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/webhook/**", "/actuator/health", "/actuator/health/**", "/error", "/",
                                "/privacidad")
                        .permitAll()
                        // Agente móvil: se autentica con su propio token (ver AgenteMovilController), no con sesión
                        .requestMatchers("/api/agente/**").permitAll()
                        // Solo el administrador vincula o desvincula celulares
                        .requestMatchers(HttpMethod.POST, "/panel/ingresos/**").hasRole(Rol.ADMIN.name())
                        .requestMatchers("/panel/login", "/panel/recuperar", "/panel/recuperar/**",
                                "/panel/estilos/**", "/panel/js/**")
                        .permitAll()
                        // HU-16: entre la contraseña y el código solo se puede ver la pantalla del código
                        .requestMatchers("/panel/2fa", "/panel/2fa/**").hasAuthority(AccesoService.PENDIENTE_2FA)
                        // HU-18: el auditor puede mirar todo, pero solo el administrador modifica la lista blanca
                        .requestMatchers(HttpMethod.POST, "/panel/lista-blanca/**").hasRole(Rol.ADMIN.name())
                        // HU-18: solo el administrador gestiona usuarios (el auditor ni siquiera los ve)
                        .requestMatchers("/panel/usuarios", "/panel/usuarios/**").hasRole(Rol.ADMIN.name())
                        .requestMatchers("/panel/**").hasAnyRole(Rol.ADMIN.name(), Rol.AUDITOR.name())
                        .anyRequest().denyAll())
                .csrf(c -> c.ignoringRequestMatchers("/webhook/**", "/api/agente/**"))
                .formLogin(f -> f
                        .loginPage("/panel/login")
                        .loginProcessingUrl("/panel/login")
                        .usernameParameter("usuario")
                        .passwordParameter("password")
                        .successHandler((req, res, auth) -> {
                            req.getSession().setAttribute(CuentaVigenteFilter.INICIO_SESION, Instant.now());
                            res.sendRedirect(req.getContextPath() + "/panel/2fa");
                        })
                        .failureHandler((req, res, ex) -> {
                            String usuario = req.getParameter("usuario");
                            if (ex instanceof LockedException || ex instanceof DisabledException) {
                                auditoria.registrarComo(AccesoService.normalizarUsuario(usuario),
                                        CategoriaAuditoria.ACCESO, "LOGIN_RECHAZADO",
                                        AccesoService.normalizarUsuario(usuario), "Cuenta bloqueada o inactiva");
                            } else if (ex instanceof BadCredentialsException) {
                                acceso.registrarFalloPassword(usuario);
                            }
                            res.sendRedirect(req.getContextPath() + "/panel/login?error");
                        }))
                .logout(l -> l
                        .logoutUrl("/panel/salir")
                        .logoutSuccessUrl("/panel/login?salio")
                        .deleteCookies("JSESSIONID"))
                // HU-18: id de sesión nuevo al autenticarse y una sola sesión abierta por usuario
                .sessionManagement(s -> s
                        .sessionFixation(f -> f.changeSessionId())
                        .maximumSessions(1)
                        .expiredUrl("/panel/login?expiro"))
                .addFilterBefore(new CuentaVigenteFilter(administradores), AuthorizationFilter.class)
                .exceptionHandling(e -> e.accessDeniedHandler((req, res, ex) -> {
                    if (pendienteDeCodigo(req.getUserPrincipal() instanceof Authentication a ? a : null)) {
                        res.sendRedirect(req.getContextPath() + "/panel/2fa");
                    } else if (req.getRequestURI().startsWith(req.getContextPath() + "/panel/2fa")) {
                        res.sendRedirect(req.getContextPath() + "/panel");
                    } else {
                        res.sendError(403);
                    }
                }))
                .headers(h -> h
                        .contentSecurityPolicy(csp -> csp.policyDirectives(CSP))
                        // El enlace de recuperación lleva el token en la URL: que no se filtre en el Referer
                        .referrerPolicy(r -> r.policy(ReferrerPolicy.NO_REFERRER))
                        // Escaneo OWASP ZAP: el panel no usa cámara, micrófono, ubicación ni pagos
                        .permissionsPolicyHeader(p -> p.policy(
                                "camera=(), microphone=(), geolocation=(), payment=(), usb=()"))
                        // Aislamiento entre orígenes: otra web no puede abrir el panel ni cargar sus recursos
                        .crossOriginOpenerPolicy(c -> c.policy(
                                CrossOriginOpenerPolicyHeaderWriter.CrossOriginOpenerPolicy.SAME_ORIGIN))
                        .crossOriginResourcePolicy(c -> c.policy(
                                CrossOriginResourcePolicyHeaderWriter.CrossOriginResourcePolicy.SAME_ORIGIN)));
        return http.build();
    }

    private static boolean pendienteDeCodigo(Authentication auth) {
        return auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> AccesoService.PENDIENTE_2FA.equals(a.getAuthority()));
    }
}
