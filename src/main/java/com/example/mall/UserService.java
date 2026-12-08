package com.example.mall;

import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final Pbkdf2PasswordEncoder passwordEncoder =
            Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8();
    private final String dummyPasswordHash = passwordEncoder.encode("unused-login-password");

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public RegisteredUser register(String username, String password) {
        String passwordHash = hashPassword(password);
        return userRepository.insert(username, passwordHash);
    }

    public RegisteredUser login(String username, String password) {
        UserRepository.Account account = userRepository.findByUsername(username);

        // 没找到用户时也做一次同样的密码核对，避免通过响应耗时区分用户是否存在。
        String storedHash = account == null ? dummyPasswordHash : account.passwordHash();

        boolean matches = passwordEncoder.matches(password, storedHash);

        if (!matches || account == null) {
            return null;
        }
        return new RegisteredUser(account.id(), account.username());
    }

    private String hashPassword(String password) {
        return passwordEncoder.encode(password);
    }
}
