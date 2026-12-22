package com.deepinterview.skilltree.web;

import com.deepinterview.skilltree.service.SkillTreeService;
import com.deepinterview.user.security.AppUserDetails;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 专业知识（知识树）只读接口。
 */
@RestController
@RequestMapping("/api/v1/skill-trees")
public class SkillTreeController {

    private final SkillTreeService skillTreeService;

    public SkillTreeController(SkillTreeService skillTreeService) {
        this.skillTreeService = skillTreeService;
    }

    @GetMapping
    public List<SkillTreeDtos.TreeSummaryView> list(@AuthenticationPrincipal AppUserDetails principal) {
        return skillTreeService.list(principal.userId());
    }

    @GetMapping("/{id}")
    public SkillTreeDtos.TreeDetailView detail(@AuthenticationPrincipal AppUserDetails principal,
                                               @PathVariable("id") Long id) {
        return skillTreeService.detail(principal.userId(), id);
    }
}
