package com.example.mall;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class UserController {

    static final String LOGIN_USER = "loginUser";

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @PostMapping("/users/login")
    public RegisteredUser login(@RequestBody LoginRequest request, HttpServletRequest httpRequest) {
        String username = request.getUsername();
        String password = request.getPassword();
        if (username == null || username.isBlank() || password == null || password.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请输入用户名和密码");
        }

        username = username.strip();
        if (username.codePointCount(0, username.length()) > 50
                || password.codePointCount(0, password.length()) > 128) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "用户名或密码过长");
        }

        RegisteredUser user = userService.login(username, password);
        if (user == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "用户名或密码错误");
        }

        HttpSession session = httpRequest.getSession();
        // 核对密码成功后换一个会话编号。
        httpRequest.changeSessionId();
        // TODO（登录状态）：把登录成功的 user 存进 session，键用 LOGIN_USER。
        // 提示：session.setAttribute(键, 值)。
session.setAttribute(LOGIN_USER,user);
        return user;
    }

    @PostMapping("/users/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(HttpServletRequest httpRequest) {
        // 只获取已有会话。
        HttpSession session = httpRequest.getSession(false);
        if (session != null) {
            // TODO（退出登录）：用 session 的 invalidate() 方法让当前会话失效。
            // 补写时替换下面整行占位代码。
            session.invalidate();
        }
    }

    @GetMapping("/users/me")
    public RegisteredUser getCurrentUser(HttpServletRequest httpRequest) {
        // false 表示只取已有会话。
        HttpSession session = httpRequest.getSession(false);
        if (session != null) {
            RegisteredUser user = (RegisteredUser) session.getAttribute(LOGIN_USER);
            if (user != null) {
                return user;
            }
        }
        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "请先登录");
    }

    @PostMapping("/users/register")
    @ResponseStatus(HttpStatus.CREATED)
    public RegisteredUser register(@RequestBody RegisterRequest request) {
        String username = request.getUsername();
        String password = request.getPassword();
        if (username == null || username.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请输入用户名");
        }
        username = username.strip();
        if (username.codePointCount(0, username.length()) > 50) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "用户名最多 50 个字符");
        }
        int passwordLength = password == null ? 0 : password.codePointCount(0, password.length());
        if (passwordLength < 8 || passwordLength > 128) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "密码须为 8 到 128 个字符");
        }

        RegisteredUser user = userService.register(username, password);
        if (user == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "用户名已被使用");
        }
        return user;
    }
}
