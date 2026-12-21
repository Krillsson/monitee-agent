package com.krillsson.sysapi.security

import com.krillsson.sysapi.config.YAMLConfigFile
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.security.config.Customizer.withDefaults
import org.springframework.security.config.annotation.authentication.builders.AuthenticationManagerBuilder
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.web.PortMapper
import org.springframework.security.web.PortMapperImpl
import org.springframework.security.web.SecurityFilterChain

@Configuration
@EnableWebSecurity
class WebSecurityConfig {

    @Bean
    fun securityFilterChain(
        http: HttpSecurity,
        yamlConfigFile: YAMLConfigFile,
        @Value("\${http.port}") httpPort: Int,
        @Value("\${server.port}") httpsPort: Int
    ): SecurityFilterChain? {
        http.requestCache { it.disable() }
        http.logout { it.disable() }
        http.csrf { it.disable() }
        http.servletApi { it.disable() }
        if (yamlConfigFile.forwardHttpToHttps) {
            http.setSharedObject(PortMapper::class.java, httpsPortMapper(httpPort, httpsPort))
            http.redirectToHttps(withDefaults())
        }

        return http.authorizeHttpRequests { authorizationManagerRequestMatcherRegistry ->
            authorizationManagerRequestMatcherRegistry
                .requestMatchers("/actuator/health").permitAll()
                .requestMatchers("/**").authenticated()
        }
            .httpBasic(withDefaults())
            .build()
    }

    private fun httpsPortMapper(httpPort: Int, httpsPort: Int): PortMapper =
        PortMapperImpl().apply { setPortMappings(mapOf(httpPort.toString() to httpsPort.toString())) }

    @Autowired
    fun configure(auth: AuthenticationManagerBuilder, yamlConfigFile: YAMLConfigFile, passwordEncoder: PasswordEncoder) {
        auth
            .inMemoryAuthentication()
            .withUser(yamlConfigFile.user.username)
            .password(passwordEncoder.encode(yamlConfigFile.user.password))
            .authorities("ROLE_USER")
    }
}