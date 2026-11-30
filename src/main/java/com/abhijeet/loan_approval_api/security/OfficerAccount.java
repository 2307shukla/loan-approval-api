package com.abhijeet.loan_approval_api.security;

import com.abhijeet.loan_approval_api.entity.User;
import com.abhijeet.loan_approval_api.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Creates or updates the loan officer from ADMIN_USERNAME / ADMIN_PASSWORD. */
@Component
public class OfficerAccount implements ApplicationRunner {

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final String username;
    private final String password;

    public OfficerAccount(UserRepository users, PasswordEncoder encoder,
                          @Value("${admin.username:}") String username,
                          @Value("${admin.password:}") String password) {
        this.users = users;
        this.encoder = encoder;
        this.username = username;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (username.isBlank()) {
            return;
        }
        if (password.length() < 12) {
            throw new IllegalStateException("ADMIN_PASSWORD must be at least 12 characters");
        }
        User user = users.findByUsername(username);
        if (user == null) {
            user = new User();
            user.setUsername(username);
        }
        user.setPassword(encoder.encode(password));
        user.setRole("ADMIN");
        users.save(user);
    }
}
