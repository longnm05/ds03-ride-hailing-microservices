package com.ds03.identity.auth;

import com.ds03.identity.event.UserRegisteredEvent;
import com.ds03.identity.user.AppUser;
import com.ds03.identity.user.UserRepository;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthService {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RabbitTemplate rabbitTemplate;
    private final String exchangeName;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            RabbitTemplate rabbitTemplate,
            @Value("${app.messaging.exchange}") String exchangeName) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.rabbitTemplate = rabbitTemplate;
        this.exchangeName = exchangeName;
    }

    public AuthResponse register(RegisterRequest request, String correlationId) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmail(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email đã được đăng ký");
        }

        AppUser user = userRepository.save(new AppUser(email, request.fullName(), passwordEncoder.encode(request.password()), request.role()));
        UserRegisteredEvent event = new UserRegisteredEvent(
                UUID.randomUUID(), correlationId, user.getId(), user.getFullName(), user.getEmail(), user.getRole(), Instant.now());
        rabbitTemplate.convertAndSend(exchangeName, "user.registered", event);

        return toResponse(user);
    }

    public AuthResponse login(LoginRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        AppUser user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Email hoặc mật khẩu không đúng"));
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Email hoặc mật khẩu không đúng");
        }
        return toResponse(user);
    }

    private AuthResponse toResponse(AppUser user) {
        return new AuthResponse(user.getId(), user.getFullName(), user.getEmail(), user.getRole(), jwtService.createToken(user));
    }
}
