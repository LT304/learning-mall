package com.example.mall;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class AdminAccess {

    private final UserRepository userRepository;

    public AdminAccess(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    void requireAdmin(RegisteredUser user) {
        if (user == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "请先登录");
        }

        String role = userRepository.findRoleById(user.id());
        // TODO（管理员权限）：检查 role。只有 ADMIN 可以继续，其余情况都抛出下方的 403。
        // 比较字符串用 equals。把固定的 "ADMIN" 写在点号左边，role 为 null 时也能安全比较。
       if (!"ADMIN".equals(role)){
           throw new ResponseStatusException(HttpStatus.FORBIDDEN,"需要管理员权限");
       }
    }
}
