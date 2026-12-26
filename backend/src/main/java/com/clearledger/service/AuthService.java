package com.clearledger.service;

import com.clearledger.dto.AuthDtos.AuthResponse;
import com.clearledger.dto.AuthDtos.LoginRequest;
import com.clearledger.dto.AuthDtos.RegisterRequest;
import com.clearledger.dto.AuthDtos.UserProfileResponse;
import com.clearledger.entity.Customer;
import com.clearledger.entity.User;
import com.clearledger.entity.enums.Role;
import com.clearledger.exception.ApiException;
import com.clearledger.repository.CustomerRepository;
import com.clearledger.repository.UserRepository;
import com.clearledger.security.JwtService;
import com.clearledger.security.SecurityUtils;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final CustomerRepository customerRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final UserDetailsService userDetailsService;
    private final JwtService jwtService;
    private final AuditService auditService;
    private final SecurityUtils securityUtils;

    public AuthService(
            UserRepository userRepository,
            CustomerRepository customerRepository,
            PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager,
            UserDetailsService userDetailsService,
            JwtService jwtService,
            AuditService auditService,
            SecurityUtils securityUtils) {
        this.userRepository = userRepository;
        this.customerRepository = customerRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.userDetailsService = userDetailsService;
        this.jwtService = jwtService;
        this.auditService = auditService;
        this.securityUtils = securityUtils;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = request.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "EMAIL_ALREADY_EXISTS", "An account with this email already exists.");
        }

        User user = new User();
        user.setFullName(request.fullName().trim());
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole(Role.ROLE_CUSTOMER);
        user.setEnabled(true);
        user = userRepository.save(user);

        Customer customer = new Customer();
        customer.setUser(user);
        customer.setCustomerCode("CUST-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase());
        customer.setPhone(request.phone());
        customer.setAddress(request.address());
        customer.setKycStatus("VERIFIED");
        customer = customerRepository.save(customer);

        auditService.logAs(user.getEmail(), user.getRole().name(),
                "USER_REGISTERED", "USER", customer.getCustomerCode(),
                Map.of("email", user.getEmail(), "role", user.getRole().name()), null);

        UserDetails userDetails = userDetailsService.loadUserByUsername(user.getEmail());
        String token = jwtService.generateToken(userDetails, user.getRole().name(), user.getId());
        return new AuthResponse(token, "Bearer", jwtService.getExpirationMs(), toProfile(user, customer));
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        String email = request.email().trim().toLowerCase();
        authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(email, request.password()));

        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid email or password."));
        Customer customer = customerRepository.findByUserId(user.getId()).orElse(null);

        auditService.logAs(user.getEmail(), user.getRole().name(),
                "USER_LOGIN", "USER", String.valueOf(user.getId()),
                Map.of("email", user.getEmail(), "role", user.getRole().name()), null);

        UserDetails userDetails = userDetailsService.loadUserByUsername(user.getEmail());
        String token = jwtService.generateToken(userDetails, user.getRole().name(), user.getId());
        return new AuthResponse(token, "Bearer", jwtService.getExpirationMs(), toProfile(user, customer));
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getCurrentProfile() {
        User user = securityUtils.getCurrentUser();
        Customer customer = customerRepository.findByUserId(user.getId()).orElse(null);
        return toProfile(user, customer);
    }

    private UserProfileResponse toProfile(User user, Customer customer) {
        return new UserProfileResponse(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.getRole(),
                customer != null ? customer.getCustomerCode() : null,
                customer != null ? customer.getKycStatus() : "SYSTEM",
                customer != null ? customer.getPhone() : null
        );
    }
}
