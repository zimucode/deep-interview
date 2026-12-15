package com.deepinterview.user.web;

import com.deepinterview.user.domain.AppUser;
import com.deepinterview.user.domain.CurrentUser;
import com.deepinterview.user.service.UserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final UserService userService;

    public AuthController(UserService userService) {
        this.userService = userService;
    }

    /**
     * 邮箱注册。注册成功后返回用户信息，登录由前端紧接着调用 POST /api/v1/auth/login 完成。
     */
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public CurrentUser register(@Valid @RequestBody RegisterRequest request) {
        AppUser user = userService.register(request.email(), request.password(), request.displayName());
        return userService.toCurrentUser(user);
    }

    public record RegisterRequest(
            @NotBlank(message = "邮箱不能为空")
            @Email(message = "邮箱格式不正确")
            @Size(max = 254, message = "邮箱过长")
            String email,
            @NotBlank(message = "密码不能为空")
            @Size(min = 8, max = 64, message = "密码长度需为 8-64 位")
            String password,
            @Size(max = 50, message = "显示名不能超过 50 个字符")
            String displayName) {
    }
}
