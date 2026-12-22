package com.deepinterview.review.web;

import com.deepinterview.review.service.ReviewService;
import com.deepinterview.user.security.AppUserDetails;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 知识复习接口：覆盖度 + 风险主视图，节点详情带证据来源。
 */
@RestController
@RequestMapping("/api/v1/review")
public class ReviewController {

    private final ReviewService reviewService;

    public ReviewController(ReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @GetMapping("/overview")
    public ReviewDtos.OverviewResponse overview(@AuthenticationPrincipal AppUserDetails principal,
                                                @RequestParam(value = "treeId", required = false) Long treeId) {
        return reviewService.overview(principal.userId(), treeId);
    }

    @GetMapping("/nodes/{id}")
    public ReviewDtos.NodeDetailResponse nodeDetail(@AuthenticationPrincipal AppUserDetails principal,
                                                    @PathVariable("id") Long id) {
        return reviewService.nodeDetail(principal.userId(), id);
    }
}