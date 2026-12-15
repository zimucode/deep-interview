package com.deepinterview.user.web;

import com.deepinterview.user.domain.CurrentUser;
import com.deepinterview.user.security.AppUserDetails;
import com.deepinterview.user.service.AvatarService;
import com.deepinterview.user.service.UserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/me")
public class MeController {

    private final UserService userService;
    private final AvatarService avatarService;

    public MeController(UserService userService, AvatarService avatarService) {
        this.userService = userService;
        this.avatarService = avatarService;
    }

    @GetMapping
    public CurrentUser currentUser(@AuthenticationPrincipal AppUserDetails principal) {
        return userService.toCurrentUser(userService.findById(principal.userId()));
    }

    @PutMapping("/profile")
    public CurrentUser updateProfile(
            @AuthenticationPrincipal AppUserDetails principal,
            @Valid @RequestBody ProfileRequest request) {
        CurrentUser updated = userService.updateProfile(principal.userId(), request.displayName(), request.bio());
        return updated != null ? updated : currentUser(principal);
    }

    /**
     * 上传或替换当前用户头像（PNG/JPG/WebP，最大 2MB）。
     */
    @PostMapping(value = "/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public CurrentUser uploadAvatar(
            @AuthenticationPrincipal AppUserDetails principal,
            @RequestPart("file") MultipartFile file) {
        return avatarService.uploadAvatar(principal.userId(), file);
    }

    /**
     * 删除自定义头像，恢复默认文字头像。
     */
    @DeleteMapping("/avatar")
    public CurrentUser deleteAvatar(@AuthenticationPrincipal AppUserDetails principal) {
        return avatarService.removeAvatar(principal.userId());
    }

    /**
     * 读取当前用户的自定义头像。v 为头像存储键，用于区分不同版本与避免缓存旧图。
     */
    @GetMapping("/avatar")
    public ResponseEntity<byte[]> avatar(
            @AuthenticationPrincipal AppUserDetails principal,
            @RequestParam(value = "v", required = false) String version) {
        AvatarService.AvatarResource avatar = avatarService.loadAvatar(principal.userId(), version);
        MediaType mediaType = MediaType.parseMediaType(avatar.contentType());
        return ResponseEntity.ok()
                .contentType(mediaType)
                .contentLength(avatar.content().length)
                .cacheControl(CacheControl.maxAge(365, TimeUnit.DAYS).cachePrivate().immutable())
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                .body(avatar.content());
    }

    /**
     * 个人资料更新请求。
     *
     * @param displayName 显示名，留空则不显示
     * @param bio         个人简介，可选
     */
    public record ProfileRequest(
            @Size(max = 50, message = "显示名不能超过 50 个字符") String displayName,
            @Size(max = 500, message = "个人简介不能超过 500 个字符") String bio) {
    }
}
