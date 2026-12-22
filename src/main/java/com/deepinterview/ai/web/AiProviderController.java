package com.deepinterview.ai.web;

import com.deepinterview.ai.service.AiProviderService;
import com.deepinterview.user.security.AppUserDetails;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 个人模型接入接口。所有操作只针对当前登录用户的配置。
 */
@RestController
@RequestMapping("/api/v1/ai-providers")
public class AiProviderController {

    private final AiProviderService aiProviderService;

    public AiProviderController(AiProviderService aiProviderService) {
        this.aiProviderService = aiProviderService;
    }

    @GetMapping
    public List<AiProviderDtos.ProviderView> list(@AuthenticationPrincipal AppUserDetails principal) {
        return aiProviderService.list(principal.userId());
    }

    @PutMapping("/{provider}")
    public AiProviderDtos.ProviderView save(@AuthenticationPrincipal AppUserDetails principal,
                                            @PathVariable("provider") String provider,
                                            @RequestBody AiProviderDtos.UpsertRequest request) {
        return aiProviderService.save(principal.userId(), provider, request);
    }

    @DeleteMapping("/{provider}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal AppUserDetails principal,
                                       @PathVariable("provider") String provider) {
        aiProviderService.delete(principal.userId(), provider);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{provider}/test")
    public AiProviderDtos.TestResult test(@AuthenticationPrincipal AppUserDetails principal,
                                          @PathVariable("provider") String provider) {
        return aiProviderService.test(principal.userId(), provider);
    }

    @PostMapping("/{provider}/activate")
    public AiProviderDtos.ProviderView activate(@AuthenticationPrincipal AppUserDetails principal,
                                                @PathVariable("provider") String provider) {
        return aiProviderService.activate(principal.userId(), provider);
    }
}
